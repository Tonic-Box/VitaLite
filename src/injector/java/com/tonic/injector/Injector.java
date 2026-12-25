package com.tonic.injector;

import com.tonic.classloader.SignedClasses;
import com.tonic.injector.annotations.ClassMod;
import com.tonic.injector.annotations.Construct;
import com.tonic.injector.annotations.Disable;
import com.tonic.injector.annotations.FieldHook;
import com.tonic.injector.annotations.Inject;
import com.tonic.injector.annotations.Insert;
import com.tonic.injector.annotations.MethodHook;
import com.tonic.injector.annotations.MethodOverride;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.annotations.Redirect;
import com.tonic.injector.annotations.Replace;
import com.tonic.injector.annotations.Shadow;
import com.tonic.injector.pipeline.ClassModTransformer;
import com.tonic.injector.pipeline.ConstructTransformer;
import com.tonic.injector.pipeline.DisableTransformer;
import com.tonic.injector.pipeline.FieldHookTransformer;
import com.tonic.injector.pipeline.InjectTransformer;
import com.tonic.injector.pipeline.InsertTransformer;
import com.tonic.injector.pipeline.MethodHookTransformer;
import com.tonic.injector.pipeline.MethodOverrideTransformer;
import com.tonic.injector.pipeline.RedirectTransformer;
import com.tonic.injector.pipeline.ReplaceTransformer;
import com.tonic.injector.pipeline.ShadowTransformer;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Classes;
import com.tonic.injector.util.MemberCheck;
import com.tonic.injector.util.Mixins;
import com.tonic.model.Libs;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.util.MappingProvider;
import com.tonic.util.dto.JClass;

import java.lang.annotation.Annotation;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Applies the client mixins and the global client patches to the gamepack.
 */
public final class Injector
{
    private static final String MIXINS = "com.tonic.mixins";
    private static final String NAMED = "Named";

    public static final Map<String, ClassFile> gamepack = new HashMap<>();
    private static final Map<Class<? extends Annotation>, Transformer> TRANSFORMERS = new LinkedHashMap<>();

    static
    {
        TRANSFORMERS.put(MethodHook.class, MethodHookTransformer::patch);
        TRANSFORMERS.put(Replace.class, ReplaceTransformer::patch);
        TRANSFORMERS.put(MethodOverride.class, MethodOverrideTransformer::patch);
        TRANSFORMERS.put(Shadow.class, ShadowTransformer::patch);
        TRANSFORMERS.put(Construct.class, ConstructTransformer::patch);
        TRANSFORMERS.put(Disable.class, DisableTransformer::patch);
        TRANSFORMERS.put(FieldHook.class, FieldHookTransformer::patch);
        TRANSFORMERS.put(Insert.class, InsertTransformer::patch);
        TRANSFORMERS.put(Redirect.class, RedirectTransformer::patch);
        TRANSFORMERS.put(ClassMod.class, ClassModTransformer::patch);
    }

    private interface Transformer
    {
        void patch(ClassFile mixin, MethodEntry method) throws ReflectiveOperationException;
    }

    private Injector()
    {
    }

    /**
     * Patches every client class that is not signature checked and records the changed ones.
     *
     * @param libs the RuneLite artifacts
     * @param patches where to record the changes
     * @return the patched classes by name, with the annotations naming their members removed
     * @throws Exception if a mixin's target is missing or the classes cannot be read or written
     */
    public static Map<String, byte[]> patch(Libs libs, PatchGenerator patches) throws Exception
    {
        Map<String, byte[]> originals = new TreeMap<>(libs.getGamepack().classes);
        originals.forEach((name, bytes) -> gamepack.put(name, Classes.load(bytes)));
        List<ClassFile> mixins = Mixins.in(MIXINS);
        for (ClassFile mixin : mixins)
        {
            ClassFile target = target(mixin);
            mixin.getInterfaceNames().forEach(target::addInterface);
        }
        for (ClassFile mixin : mixins)
        {
            apply(mixin, target(mixin));
        }
        Map<String, byte[]> clean = new TreeMap<>();
        for (Map.Entry<String, byte[]> original : originals.entrySet())
        {
            if (SignedClasses.contains(original.getKey()))
            {
                continue;
            }
            ClassFile classFile = gamepack.get(original.getKey());
            FieldHookTransformer.instrument(classFile);
            OSGlobalMixin.patch(classFile);
            MemberCheck.verifyVitaLite(classFile);
            patches.gamepack(original.getKey(), original.getValue(), classFile.write());
            unname(classFile);
            clean.put(original.getKey(), classFile.write());
        }
        return clean;
    }

    private static ClassFile target(ClassFile mixin) throws ClassNotFoundException
    {
        Mixin annotation = Annotations.get(mixin, Mixin.class);
        ClassFile target;
        if (annotation.isInterface())
        {
            target = gamepack.values().stream().filter(candidate -> candidate.getInterfaceNames().contains(annotation.value())).findFirst().orElse(null);
        }
        else
        {
            JClass mapped = MappingProvider.getClass(annotation.value());
            if (mapped == null)
            {
                throw new ClassNotFoundException("Could not find mapping for mixin target class: " + annotation.value());
            }
            target = gamepack.get(mapped.getObfuscatedName());
        }
        if (target == null)
        {
            throw new ClassNotFoundException("Could not find target class for mixin: " + annotation.value());
        }
        return target;
    }

    private static void apply(ClassFile mixin, ClassFile target) throws ReflectiveOperationException
    {
        for (FieldEntry field : mixin.getFields())
        {
            if (Annotations.has(field, Inject.class))
            {
                InjectTransformer.patch(target, field);
            }
            if (Annotations.has(field, Shadow.class))
            {
                ShadowTransformer.patch(mixin, field);
            }
        }
        applyMethods(mixin, target);
    }

    static void applyMethods(ClassFile mixin, ClassFile target) throws ReflectiveOperationException
    {
        for (MethodEntry method : List.copyOf(mixin.getMethods()))
        {
            if (Annotations.has(method, Inject.class) || !Annotations.hasAny(method))
            {
                InjectTransformer.patch(target, mixin, method);
            }
            for (Map.Entry<Class<? extends Annotation>, Transformer> transformer : TRANSFORMERS.entrySet())
            {
                if (Annotations.has(method, transformer.getKey()))
                {
                    transformer.getValue().patch(mixin, method);
                }
            }
        }
    }

    private static void unname(ClassFile classFile)
    {
        Annotations.strip(classFile, false, NAMED);
        classFile.getFields().forEach(field -> Annotations.strip(field, false, NAMED));
        classFile.getMethods().forEach(method -> Annotations.strip(method, false, NAMED));
    }
}

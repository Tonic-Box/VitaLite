package com.tonic.injector;

import com.tonic.classloader.SignedClasses;
import com.tonic.injector.annotations.Shadow;
import com.tonic.injector.pipeline.ShadowTransformer;
import com.tonic.injector.util.Annotations;
import com.tonic.injector.util.Classes;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.injector.util.MemberCheck;
import com.tonic.injector.util.Mixins;
import com.tonic.model.Libs;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Applies the RuneLite mixins to the RuneLite client classes.
 */
public final class RLInjector
{
    private static final String MIXINS = "com.tonic.rlmixins";

    public static final Map<String, ClassFile> runelite = new HashMap<>();

    private RLInjector()
    {
    }

    /**
     * Patches the RuneLite classes that are not signature checked and records the changed ones.
     *
     * @param libs the RuneLite artifacts
     * @param patches where to record the changes
     * @throws Exception if the classes cannot be read or written or a hook that edits a class itself fails
     */
    public static void patch(Libs libs, PatchGenerator patches) throws Exception
    {
        Map<String, byte[]> originals = new TreeMap<>(libs.getRunelite().classes);
        originals.keySet().removeIf(SignedClasses::contains);
        originals.forEach((name, bytes) -> runelite.put(name.replace('.', '/'), Classes.load(bytes)));
        Set<String> targets = new TreeSet<>();
        for (ClassFile mixin : Mixins.in(MIXINS))
        {
            targets.add(Mixins.target(mixin));
            apply(mixin, runelite.get(Mixins.target(mixin)));
        }
        for (String target : targets)
        {
            ClassFile patched = runelite.get(target);
            if (InjectionFailures.require(patched != null, "RuneLite mixin target " + target + " not found"))
            {
                MemberCheck.verify(patched, runelite);
            }
        }
        for (Map.Entry<String, byte[]> original : originals.entrySet())
        {
            ClassFile classFile = runelite.get(original.getKey().replace('.', '/'));
            MemberCheck.verifyVitaLite(classFile);
            patches.runelite(original.getKey(), original.getValue(), classFile.write());
        }
    }

    private static void apply(ClassFile mixin, ClassFile target) throws ReflectiveOperationException
    {
        for (FieldEntry field : mixin.getFields())
        {
            if (Annotations.has(field, Shadow.class))
            {
                ShadowTransformer.patch(mixin, field, target);
            }
        }
        Injector.applyMethods(mixin, target);
    }
}

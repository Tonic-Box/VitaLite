package com.tonic.mixins;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.api.TModel;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.annotations.ClassMod;
import com.tonic.injector.annotations.Inject;
import com.tonic.injector.annotations.Mixin;
import com.tonic.injector.annotations.Shadow;
import com.tonic.injector.util.Code;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.util.MappingProvider;
import com.tonic.util.dto.JClass;
import com.tonic.util.dto.JMethod;

@Mixin("Model")
public abstract class TModelMixin implements TModel
{
    @Shadow("vertexLabels")
    public int[][] vertexLabels;

    @Shadow("faceTransparencies")
    public byte[] faceTransparencies;

    @Inject
    @Override
    public int[][] getVertexGroups()
    {
        return vertexLabels;
    }

    @Inject
    @Override
    public void setFaceTransparencies(byte[] transparencies)
    {
        faceTransparencies = transparencies;
    }

    /**
     * Has a model leave its face drawing, after it was picked, while the SceneCache has nothing for it to fill.
     *
     * @param model the model class
     */
    @ClassMod
    public static void skipCachedFaces(ClassFile model)
    {
        JClass mapped = MappingProvider.getClass("Model");
        for (String name : new String[]{"drawFaces", "drawSortedFaces"})
        {
            JMethod draw = MappingProvider.getMethod(mapped, name);
            MethodEntry method = model.getMethod(draw.getObfuscatedName(), draw.getDescriptor());
            if (method != null)
            {
                Code.atStart(new CodeWriter(method), CodeBuilder.detached().invokestatic("com/tonic/services/SceneCache", "skipsFaces", "()Z").ifeq("fill").vreturn().label("fill"));
            }
        }
    }
}

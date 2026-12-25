package com.tonic.injector.util;

import com.tonic.yabr.builder.AnnotationBuilder;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MemberEntry;
import com.tonic.yabr.parser.attribute.Attribute;
import com.tonic.yabr.parser.attribute.RuntimeVisibleAnnotationsAttribute;
import com.tonic.yabr.parser.attribute.annotation.ElementValue;
import com.tonic.yabr.parser.attribute.annotation.ElementValuePair;
import com.tonic.yabr.parser.attribute.annotation.EnumConst;
import com.tonic.yabr.type.TypeDescriptor;

import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the annotations of parsed classes and members as instances of their annotation types.
 */
public final class Annotations
{
    private Annotations()
    {
    }

    /**
     * @param classFile a class
     * @param type an annotation type
     * @return the class's annotation of that type, or null
     */
    public static <A extends Annotation> A get(ClassFile classFile, Class<A> type)
    {
        return find(classFile.getClassAttributes(), classFile.getConstPool(), type);
    }

    /**
     * @param member a field or method
     * @param type an annotation type
     * @return the member's annotation of that type, or null
     */
    public static <A extends Annotation> A get(MemberEntry member, Class<A> type)
    {
        return find(member.getAttributes(), member.getClassFile().getConstPool(), type);
    }

    /**
     * @param member a field or method
     * @param type an annotation type
     * @return whether the member carries an annotation of that type
     */
    public static boolean has(MemberEntry member, Class<? extends Annotation> type)
    {
        return get(member, type) != null;
    }

    /**
     * @param member a field or method
     * @return whether the member carries any annotation
     */
    public static boolean hasAny(MemberEntry member)
    {
        return !all(member.getAttributes()).isEmpty();
    }

    /**
     * Removes the annotations of a member whose type descriptor contains a text.
     *
     * @param member a field or method
     * @param visible whether to remove from the runtime-visible or the invisible annotations
     * @param text the text to look for in each annotation's type descriptor
     */
    public static void strip(MemberEntry member, boolean visible, String text)
    {
        strip(member.getAttributes(), member.getClassFile().getConstPool(), visible, text);
    }

    /**
     * Removes the annotations of a class whose type descriptor contains a text.
     *
     * @param classFile a class
     * @param visible whether to remove from the runtime-visible or the invisible annotations
     * @param text the text to look for in each annotation's type descriptor
     */
    public static void strip(ClassFile classFile, boolean visible, String text)
    {
        strip(classFile.getClassAttributes(), classFile.getConstPool(), visible, text);
    }

    /**
     * Adds runtime-visible marker annotations to a member.
     *
     * @param member a field or method
     * @param descriptors the type descriptor of each annotation
     */
    public static void mark(MemberEntry member, String... descriptors)
    {
        for (String descriptor : descriptors)
        {
            AnnotationBuilder.of(descriptor).attachTo(member, member.getClassFile().getConstPool());
        }
    }

    private static void strip(List<Attribute> attributes, ConstPool constPool, boolean visible, String text)
    {
        for (Attribute attribute : attributes)
        {
            if (attribute instanceof RuntimeVisibleAnnotationsAttribute && ((RuntimeVisibleAnnotationsAttribute) attribute).isVisible() == visible)
            {
                ((RuntimeVisibleAnnotationsAttribute) attribute).getAnnotations().removeIf(annotation -> utf8(constPool, annotation.getTypeIndex()).contains(text));
                attribute.updateLength();
            }
        }
        attributes.removeIf(attribute -> attribute instanceof RuntimeVisibleAnnotationsAttribute && ((RuntimeVisibleAnnotationsAttribute) attribute).getAnnotations().isEmpty());
    }

    private static List<com.tonic.yabr.parser.attribute.annotation.Annotation> all(List<Attribute> attributes)
    {
        List<com.tonic.yabr.parser.attribute.annotation.Annotation> annotations = new ArrayList<>();
        for (Attribute attribute : attributes)
        {
            if (attribute instanceof RuntimeVisibleAnnotationsAttribute)
            {
                annotations.addAll(((RuntimeVisibleAnnotationsAttribute) attribute).getAnnotations());
            }
        }
        return annotations;
    }

    private static <A extends Annotation> A find(List<Attribute> attributes, ConstPool constPool, Class<A> type)
    {
        String descriptor = TypeDescriptor.forClass(type.getName().replace('.', '/')).getDescriptor();
        for (com.tonic.yabr.parser.attribute.annotation.Annotation annotation : all(attributes))
        {
            if (utf8(constPool, annotation.getTypeIndex()).equals(descriptor))
            {
                return instance(type, annotation, constPool);
            }
        }
        return null;
    }

    private static <A extends Annotation> A instance(Class<A> type, com.tonic.yabr.parser.attribute.annotation.Annotation annotation, ConstPool constPool)
    {
        Map<String, ElementValue> values = new HashMap<>();
        for (ElementValuePair pair : annotation.getElementValuePairs())
        {
            values.put(pair.getElementName(), pair.getValue());
        }
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, arguments) ->
        {
            if (method.getDeclaringClass() == Object.class)
            {
                return method.invoke(values, arguments);
            }
            if (method.getDeclaringClass() == Annotation.class)
            {
                return type;
            }
            ElementValue value = values.get(method.getName());
            return value == null ? method.getDefaultValue() : convert(value, method.getReturnType(), constPool);
        }));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object convert(ElementValue value, Class<?> type, ConstPool constPool) throws ClassNotFoundException
    {
        switch (value.getTag())
        {
            case 'e':
                return Enum.valueOf((Class<? extends Enum>) type, utf8(constPool, ((EnumConst) value.getValue()).getConstNameIndex()));
            case '@':
                return instance((Class<? extends Annotation>) type, (com.tonic.yabr.parser.attribute.annotation.Annotation) value.getValue(), constPool);
            case '[':
                List<ElementValue> elements = (List<ElementValue>) value.getValue();
                Object array = Array.newInstance(type.getComponentType(), elements.size());
                for (int i = 0; i < elements.size(); i++)
                {
                    Array.set(array, i, convert(elements.get(i), type.getComponentType(), constPool));
                }
                return array;
            case 's':
                return utf8(constPool, (Integer) value.getValue());
            case 'c':
                return Class.forName(TypeDescriptor.parse(utf8(constPool, (Integer) value.getValue())).getClassName(), false, Annotations.class.getClassLoader());
            case 'Z':
                return (Integer) constPool.getItem((Integer) value.getValue()).getValue() != 0;
            case 'B':
                return ((Integer) constPool.getItem((Integer) value.getValue()).getValue()).byteValue();
            case 'S':
                return ((Integer) constPool.getItem((Integer) value.getValue()).getValue()).shortValue();
            case 'C':
                return (char) (int) (Integer) constPool.getItem((Integer) value.getValue()).getValue();
            default:
                return constPool.getItem((Integer) value.getValue()).getValue();
        }
    }

    private static String utf8(ConstPool constPool, int index)
    {
        return (String) constPool.getItem(index).getValue();
    }
}

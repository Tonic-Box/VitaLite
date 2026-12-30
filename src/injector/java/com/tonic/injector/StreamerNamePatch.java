package com.tonic.injector;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.GetFieldInstruction;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.analysis.instruction.InvokeStaticInstruction;
import com.tonic.yabr.analysis.instruction.InvokeVirtualInstruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.injector.util.Code;
import com.tonic.injector.util.Gates;
import com.tonic.injector.util.InjectionFailures;
import com.tonic.injector.util.StreamerBridges;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import com.tonic.yabr.type.TypeDescriptor;
import com.tonic.util.MappingProvider;
import com.tonic.util.dto.JClass;
import com.tonic.util.dto.JField;
import com.tonic.util.dto.JMethod;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Routes the client's text draws that can show the player's name through bridges that draw a second, name-free copy for the stream.
 */
public final class StreamerNamePatch
{
    private static final String STREAMER_NAME = "com/tonic/services/streamer/StreamerName";
    private static final String BRIDGE = "streamer$text$";
    private static final String STRING = "Ljava/lang/String;";
    private static final String PLAIN = "plain";
    private static final String REPLACED_ONLY = "replacedOnly";
    private static final String GUARDED = "guarded";
    private static final String GUARD_END = "guardEnd";
    private static final String HANDLER = "handler";
    private static final int TEXT = 1;
    private static final int X = 2;
    private static final int Y = 3;
    private static final int WIDTH = 4;
    private static final int HEIGHT = 5;
    private static boolean mappingsReported;

    private enum Mode
    {
        BAND,
        BOX,
        LOGIN
    }

    private StreamerNamePatch()
    {
    }

    /**
     * Bridges the text draws of the widget, overhead text and login screen methods a client class declares.
     *
     * @param classFile a client class
     */
    public static void patch(ClassFile classFile)
    {
        JClass font = MappingProvider.getClass("Font");
        JClass abstractFont = MappingProvider.getClass("AbstractFont");
        JClass drawer = MappingProvider.getClass("WidgetDrawer");
        JClass strings = MappingProvider.getClass("Strings");
        JMethod drawLines = abstractFont == null ? null : MappingProvider.getMethod(abstractFont, "drawLines");
        JMethod drawWidgets = drawer == null ? null : MappingProvider.getMethod(drawer, "drawWidgets");
        JMethod drawOverheadText = MappingProvider.getStaticMethod("drawOverheadText");
        JMethod drawLoginScreen = MappingProvider.getStaticMethod("drawLoginScreen");
        JField welcome = strings == null ? null : MappingProvider.getField(strings, "welcomeToRuneScape");
        if (font == null || drawLines == null || drawWidgets == null || drawOverheadText == null || drawLoginScreen == null || welcome == null)
        {
            if (!mappingsReported)
            {
                mappingsReported = true;
                InjectionFailures.record("streamer name patch: Font, AbstractFont.drawLines, WidgetDrawer.drawWidgets, drawOverheadText, drawLoginScreen or Strings.welcomeToRuneScape is not mapped");
            }
            return;
        }
        Fonts fonts = new Fonts(font.getObfuscatedName(), abstractFont.getObfuscatedName(), drawLines);
        Map<String, String> bridges = new LinkedHashMap<>();
        patchMethod(classFile, drawWidgets, Mode.BAND, fonts, bridges);
        patchMethod(classFile, drawOverheadText, Mode.BAND, fonts, bridges);
        CodeWriter loginScreen = patchMethod(classFile, drawLoginScreen, Mode.LOGIN, fonts, bridges);
        if (loginScreen != null)
        {
            passWelcome(loginScreen, welcome);
        }
    }

    private static CodeWriter patchMethod(ClassFile classFile, JMethod target, Mode mode, Fonts fonts, Map<String, String> bridges)
    {
        if (!classFile.getClassName().equals(target.getOwnerObfuscatedName()))
        {
            return null;
        }
        MethodEntry method = classFile.getMethod(target.getObfuscatedName(), target.getDescriptor());
        if (!InjectionFailures.require(method != null, "streamer name patch: " + target.getName() + " not found in " + classFile.getClassName()))
        {
            return null;
        }
        CodeWriter code = new CodeWriter(method);
        int draws = 0;
        for (Instruction instruction : Code.callsTo(code, fonts::isTextDraw))
        {
            draws++;
            InvokeInsn draw = (InvokeInsn) instruction;
            Mode drawMode = fonts.isLines(draw) ? Mode.BOX : mode;
            String descriptor = Code.receiverFirst(draw);
            String key = instruction.getOpcode() + " " + draw.getOwnerClass() + "." + draw.getMethodName() + draw.getMethodDescriptor() + " " + drawMode;
            String bridge = bridges.get(key);
            if (bridge == null)
            {
                if (!InjectionFailures.require(fits(TypeDescriptor.parse(descriptor).getArgumentTypes(), drawMode), "streamer name patch: " + draw.getOwnerClass() + "." + draw.getMethodName() + draw.getMethodDescriptor() + " does not take its text and place where " + drawMode + " draws expect"))
                {
                    continue;
                }
                bridge = BRIDGE + bridges.size();
                Code.define(classFile, AccessFlags.ACC_PUBLIC | AccessFlags.ACC_STATIC, bridge, descriptor, bridge(draw, descriptor, drawMode));
                bridges.put(key, bridge);
            }
            Code.replace(code, instruction, CodeBuilder.detached().invokestatic(classFile.getClassName(), bridge, descriptor));
        }
        InjectionFailures.require(draws > 0, "streamer name patch: no text draws in " + target.getName());
        code.write();
        return code;
    }

    private static void passWelcome(CodeWriter loginScreen, JField welcome)
    {
        int passed = 0;
        for (Instruction instruction : loginScreen.getInstructionList())
        {
            if (!(instruction instanceof GetFieldInstruction))
            {
                continue;
            }
            GetFieldInstruction read = (GetFieldInstruction) instruction;
            if (read.isStatic() && read.getOwnerClass().equals(welcome.getOwnerObfuscatedName()) && read.getFieldName().equals(welcome.getObfuscatedName()))
            {
                Code.after(loginScreen, instruction, CodeBuilder.detached().invokestatic(StreamerBridges.STREAMER, "welcomeText", "(Ljava/lang/String;)Ljava/lang/String;"));
                passed++;
            }
        }
        loginScreen.write();
        InjectionFailures.require(passed > 0, "streamer name patch: the login screen does not read Strings.welcomeToRuneScape");
    }

    private static CodeBuilder bridge(InvokeInsn draw, String descriptor, Mode mode)
    {
        TypeDescriptor[] arguments = TypeDescriptor.parse(descriptor).getArgumentTypes();
        TypeDescriptor returned = TypeDescriptor.parse(descriptor).getReturnType();
        boolean returns = returned.getSort() != TypeDescriptor.VOID;
        int how = TypeDescriptor.parse(descriptor).getArgumentsSize();
        int result = how + 1;
        CodeBuilder code = Gates.read(CodeBuilder.detached(), StreamerBridges.STREAMER_MIRRORING).ifeq(PLAIN).aload(TEXT);
        switch (mode)
        {
            case BOX:
                code.iload(X).iload(Y).iload(WIDTH).iload(HEIGHT).invokestatic(STREAMER_NAME, "beginBox", "(Ljava/lang/String;IIII)I");
                break;
            case LOGIN:
                code.iload(Y).invokestatic(STREAMER_NAME, "beginLogin", "(Ljava/lang/String;I)I");
                break;
            default:
                code.iload(Y).invokestatic(STREAMER_NAME, "begin", "(Ljava/lang/String;I)I");
                break;
        }
        code.istore(how).iload(how).ifeq(PLAIN).iload(how).iconst(2).if_icmpeq(REPLACED_ONLY).label(GUARDED);
        call(code, draw, arguments, false);
        if (returns)
        {
            code.store(returned, result);
        }
        call(code.invokestatic(STREAMER_NAME, "mirror", "()V"), draw, arguments, true);
        code.pop(returned).label(GUARD_END).invokestatic(STREAMER_NAME, "done", "()V");
        if (returns)
        {
            code.load(returned, result);
        }
        code.return_(returned).label(REPLACED_ONLY);
        call(code, draw, arguments, true).return_(returned).label(PLAIN);
        call(code, draw, arguments, false).return_(returned).label(HANDLER);
        return code.invokestatic(STREAMER_NAME, "done", "()V").athrow().trycatch(GUARDED, GUARD_END, HANDLER, null);
    }

    private static boolean fits(TypeDescriptor[] arguments, Mode mode)
    {
        int last = mode == Mode.BOX ? HEIGHT : Y;
        if (arguments.length <= last || !arguments[TEXT].getDescriptor().equals(STRING))
        {
            return false;
        }
        for (int i = X; i <= last; i++)
        {
            if (arguments[i].getSort() != TypeDescriptor.INT)
            {
                return false;
            }
        }
        return true;
    }

    private static CodeBuilder call(CodeBuilder code, InvokeInsn draw, TypeDescriptor[] arguments, boolean replaced)
    {
        int slot = 0;
        for (int i = 0; i < arguments.length; i++)
        {
            if (replaced && i == TEXT)
            {
                code.invokestatic(STREAMER_NAME, "text", "()Ljava/lang/String;");
            }
            else
            {
                code.load(arguments[i], slot);
            }
            slot += arguments[i].getSize();
        }
        return code.invoke(draw);
    }

    private static final class Fonts
    {
        private final String font;
        private final String abstractFont;
        private final JMethod drawLines;

        private Fonts(String font, String abstractFont, JMethod drawLines)
        {
            this.font = font;
            this.abstractFont = abstractFont;
            this.drawLines = drawLines;
        }

        private boolean isTextDraw(InvokeInsn call)
        {
            if (!call.getOwnerClass().equals(font) && !call.getOwnerClass().equals(abstractFont))
            {
                return false;
            }
            TypeDescriptor[] arguments = TypeDescriptor.parse(call.getMethodDescriptor()).getArgumentTypes();
            int first = 0;
            if (call instanceof InvokeStaticInstruction)
            {
                if (arguments.length == 0 || !isFont(arguments[0]))
                {
                    return false;
                }
                first = 1;
            }
            else if (!(call instanceof InvokeVirtualInstruction))
            {
                return false;
            }
            if (arguments.length < first + 3 || !arguments[first].getDescriptor().equals(STRING) || arguments[first + 1].getSort() != TypeDescriptor.INT || arguments[first + 2].getSort() != TypeDescriptor.INT)
            {
                return false;
            }
            return TypeDescriptor.parse(call.getMethodDescriptor()).getReturnType().getSort() == TypeDescriptor.VOID || isLines(call);
        }

        private boolean isLines(InvokeInsn call)
        {
            return call instanceof InvokeVirtualInstruction && call.getMethodName().equals(drawLines.getObfuscatedName()) && call.getMethodDescriptor().equals(drawLines.getDescriptor());
        }

        private boolean isFont(TypeDescriptor type)
        {
            return type.getSort() == TypeDescriptor.OBJECT && (type.getInternalName().equals(font) || type.getInternalName().equals(abstractFont));
        }
    }
}

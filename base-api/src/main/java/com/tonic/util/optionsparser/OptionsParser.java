package com.tonic.util.optionsparser;

import com.tonic.util.optionsparser.annotations.CLIArgument;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class OptionsParser {

    /**
     * Parses the command line arguments and sets the fields of this class accordingly.
     * @param args
     * the command line arguments
     */
    public String[] parse(String[] args) {
        Map<String, Field> annotatedFields = new HashMap<>();
        List<String> passThruArgs = new ArrayList<>();

        Field[] fields = this.getClass().getDeclaredFields();
        for (Field field : fields)
        {
            CLIArgument annotation = field.getAnnotation(CLIArgument.class);
            if (annotation != null)
            {
                annotatedFields.put(annotation.name(), field);
            }
        }

        for (int i = 0; i < args.length; i++)
        {
            String arg = args[i];

            if (arg.equals("-help") || arg.equals("--help"))
            {
                help();
                System.exit(0);
            }

            if (!arg.startsWith("-"))
            {
                continue;
            }

            String argName = arg.substring(arg.startsWith("--") ? 2 : 1);
            String value = null;
            int equals = argName.indexOf('=');
            if (equals >= 0)
            {
                value = argName.substring(equals + 1);
                argName = argName.substring(0, equals);
            }
            boolean nextIsValue = value == null && (i + 1) < args.length && !args[i + 1].startsWith("-");

            Field field = annotatedFields.get(argName);
            if (field == null)
            {
                passThruArgs.add(arg);
                if (nextIsValue)
                {
                    passThruArgs.add(args[++i]);
                }
                continue;
            }

            if (isBoolean(field))
            {
                if (nextIsValue && (args[i + 1].equalsIgnoreCase("true") || args[i + 1].equalsIgnoreCase("false")))
                {
                    value = args[++i];
                }
                setFieldValue(field, value == null ? "true" : value);
                continue;
            }

            if (nextIsValue)
            {
                value = args[++i];
            }
            if (value == null)
            {
                System.err.println("Option --" + argName + " needs a value and was ignored.");
                continue;
            }
            setFieldValue(field, value);
        }
        for (String arg : passThruArgs)
        {
            System.out.println("Passing to RL: " + arg);
        }
        return passThruArgs.toArray(new String[0]);
    }

    public void help()
    {
        System.out.println("Usage: java -jar VitaLite.jar [options]");
        System.out.println("Options:");
        for (Field field : this.getClass().getDeclaredFields())
        {
            boolean isBooleanField = isBoolean(field);
            CLIArgument annotation = field.getAnnotation(CLIArgument.class);
            if (annotation != null && !annotation.description().isBlank())
            {
                System.out.println("  " + (isBooleanField ? "-" : "--") + annotation.name() + ": " + annotation.description());
            }
        }
    }

    /**
     * Helper method to set a field's value based on its type.
     */
    private void setFieldValue(Field field, String value) {
        try {
            field.setAccessible(true);
            Class<?> type = field.getType();

            if (type.equals(String.class))
            {
                field.set(this, value);
            }
            else if (type.equals(int.class) || type.equals(Integer.class))
            {
                field.set(this, Integer.valueOf(value));
            }
            else if (isBoolean(field))
            {
                field.set(this, Boolean.valueOf(value));
            }
        }
        catch (NumberFormatException e)
        {
            System.err.println("Option --" + field.getAnnotation(CLIArgument.class).name() + " needs a whole number, not '" + value + "'.");
            System.exit(1);
        }
        catch (IllegalAccessException e)
        {
            e.printStackTrace();
        }
    }

    private static boolean isBoolean(Field field)
    {
        return field.getType().equals(boolean.class) || field.getType().equals(Boolean.class);
    }
}

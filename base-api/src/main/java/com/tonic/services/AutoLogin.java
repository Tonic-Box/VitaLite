package com.tonic.services;

import lombok.Getter;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

public class AutoLogin
{
    @Getter
    private static String credentials = null;

    public static void setCredentials(String creds) {
        try
        {
            if(creds == null) {
                credentials = null;
                return;
            }
            if(!new File(creds).isFile()) {
                String[] parts = creds.split(":");
                if(parts.length == 2 || parts.length == 3) {
                    credentials = creds;
                    return;
                }
                System.err.println("Login details were not used: expected sessionID:characterID:displayName or the path to a credentials file.");
                return;
            }

            Properties props = readCredentials(creds);
            String sessionId = props.getProperty("JX_SESSION_ID");
            String characterId = props.getProperty("JX_CHARACTER_ID");
            String displayName = props.getProperty("JX_DISPLAY_NAME");
            if(sessionId == null || characterId == null || displayName == null) {
                System.err.println("Login details were not used: " + creds + " is missing JX_SESSION_ID, JX_CHARACTER_ID or JX_DISPLAY_NAME.");
                return;
            }
            credentials = sessionId + ":" + characterId + ":" + displayName;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Reads a properties file from the specified path.
     *
     * @param filePath Path to the credentials properties file
     * @return Properties object containing the credentials, or empty Properties if file doesn't exist or error occurs
     */
    public static Properties readCredentials(String filePath) {
        Properties properties = new Properties();

        if (filePath == null) return properties;

        File file = new File(filePath);
        if (!file.exists() || !file.isFile()) return properties;

        try (InputStreamReader reader = new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            e.printStackTrace();
        }

        return properties;
    }
}

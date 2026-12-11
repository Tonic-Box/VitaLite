package com.tonic.util.config;

import com.tonic.services.ConfigManager;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ConfigFactory {
    private static final Map<Class<?>, Object> CONFIGS = new ConcurrentHashMap<>();

    /**
     * Create a proxy-based config instance
     */
    public static <T extends VitaConfig> T create(Class<T> configInterface) {
        if (!configInterface.isInterface()) {
            throw new IllegalArgumentException("Must be an interface: " + configInterface.getName());
        }

        if (!VitaConfig.class.isAssignableFrom(configInterface)) {
            throw new IllegalArgumentException("Interface must extend VitaConfig: " + configInterface.getName());
        }

        return (T) CONFIGS.computeIfAbsent(configInterface, ConfigFactory::proxy);
    }

    private static Object proxy(Class<?> configInterface) {
        String configFileName = configInterface.getSimpleName();
        ConfigGroup group = configInterface.getAnnotation(ConfigGroup.class);
        if(group != null)
        {
            configFileName = group.value();
        }

        ConfigManager configManager = new ConfigManager(configFileName);
        ConfigProxyHandler handler = new ConfigProxyHandler(configManager);

        return Proxy.newProxyInstance(
                configInterface.getClassLoader(),
                new Class<?>[] { configInterface },
                handler
        );
    }
}
package com.tonic.vitalite;

import com.tonic.Logger;
import com.tonic.Static;
import com.tonic.logging.LogFileManager;
import com.tonic.VitaLiteOptions;
import com.tonic.bootstrap.RLUpdater;
import com.tonic.classloader.RLClassLoader;
import com.tonic.util.MappingProvider;
import com.tonic.runelite.Install;
import com.tonic.runelite.jvm.JvmParams;
import com.tonic.patch.PatchApplier;
import com.tonic.model.Libs;
import com.tonic.services.AutoLogin;
import com.tonic.services.CatFacts;
import com.tonic.services.WorldSetter;
import com.tonic.services.proxy.ProxyManager;
import com.tonic.util.LauncherCom;

import javax.swing.*;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.tonic.vitalite.Versioning.isRunningFromShadedJar;

public class Main {
    public static final Path REPOSITORY_DIR = Path.of(Static.VITA_DIR.toString(), "repository2");
    private static URL[] URLS = null;
    public static Libs LIBS;
    public static RLClassLoader CLASSLOADER;
    public static RLClassLoader CTX_CLASSLOADER;

    public static void main(String[] args) throws Exception
    {
        LogFileManager.initialize();
        VitaLiteOptions optionsParser = Static.getCliArgs();
        args = optionsParser.parse(args);
        optionsParser._checkAudio();
        if(!optionsParser.isSafeLaunch())
        {
            System.err.println("Safe launch not satisfied, VitaLite will not start.");
            System.exit(0);
        }
        if(optionsParser.getProxy() != null)
        {
            ProxyManager.process(optionsParser.getProxy());
        }
        if(optionsParser.getLegacyLogin() != null)
        {
            AutoLogin.setCredentials(optionsParser.getLegacyLogin());
        }
        if(optionsParser.getJagexLogin() != null)
        {
            AutoLogin.setCredentials(optionsParser.getJagexLogin());
        }
        if(optionsParser.getTargetBootstrap() != null)
        {
            System.setProperty("forced.runelite.version", optionsParser.getTargetBootstrap());
        }
        if(optionsParser.getWorld() > 0)
        {
            WorldSetter.setWorld(optionsParser.getWorld());
        }
        Files.createDirectories(REPOSITORY_DIR);
        JvmParams.set();
        RLUpdater.run();
        loadArtifacts();
        LIBS.releaseOther();
        loadClassLoader();
        PatchApplier.applyPatches();

        MappingProvider.getMappings().clear();
        if(optionsParser.getPort() != null)
        {
            LauncherCom.sendReadySignal(Integer.parseInt(optionsParser.getPort()), "Done");
        }
        CLASSLOADER.launch(args);
        Install.install();
        Logger.norm("VitaLite started. - Did you know... " + CatFacts.get(-1));
    }

    private static void loadArtifacts()
    {
        try
        {
            URLS = repositoryJars();
            LIBS = new Libs(URLS);
        }
        catch (Exception e) {
            e.printStackTrace();
            System.exit(0);
        }
    }

    /**
     * @return the RuneLite artifacts in the repository that the client loads itself
     * @throws IOException if the repository cannot be listed
     */
    public static URL[] repositoryJars() throws IOException
    {
        File[] jarfiles = REPOSITORY_DIR.toFile().listFiles(f ->
                f.getName().endsWith(".jar") &&
                        !f.getName().contains("guice") &&
                        !f.getName().contains("javax") &&
                        !f.getName().contains("guava") &&
                        !f.getName().contains("logback-core") &&
                        !f.getName().contains("logback-classic") &&
                        !f.getName().contains("slf4j-api")
        );
        if (jarfiles == null)
        {
            throw new IOException("cannot list " + REPOSITORY_DIR);
        }
        URL[] urls = new URL[jarfiles.length];
        for (int i = 0; i < jarfiles.length; i++)
        {
            urls[i] = jarfiles[i].toURI().toURL();
        }
        return urls;
    }

    private static void loadClassLoader() {
        CLASSLOADER = new RLClassLoader(URLS);
        CTX_CLASSLOADER = new RLClassLoader(URLS);
        if(!isRunningFromShadedJar())
            UIManager.put("ClassLoader", CLASSLOADER);
        Thread.currentThread().setContextClassLoader(CLASSLOADER);
        Static.set(CLASSLOADER, "CLASSLOADER");
    }

    public static boolean isMinMode() {
        VitaLiteOptions optionsParser = Static.getCliArgs();
        return optionsParser.isNoPlugins() || optionsParser.isMin();
    }
}
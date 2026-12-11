package com.tonic;

import com.tonic.vitalite.Main;
import com.tonic.vitalite.SelfUpdate;
import com.tonic.vitalite.Versioning;
import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import static com.tonic.util.JVMLauncher.launchInNewJVM;
import static com.tonic.vitalite.Versioning.getLiveRuneliteVersion;
import static com.tonic.vitalite.Versioning.getVitaLiteVersion;

public class VitaLite {
    public static void main(String[] args) {
        try {
            if(isSafeLaunch(args))
            {
                Main.main(args);
                return;
            }
            String currentVersion = getVitaLiteVersion();
            if(Versioning.isRunningFromShadedJar() && isOutOfDate(currentVersion, args))
            {
                return;
            }
            String[] newArgs = new String[args.length + 1];
            newArgs[0] = "-safeLaunch";
            System.arraycopy(args, 0, newArgs, 1, args.length);
            launchInNewJVM("com.tonic.vitalite.Main", buildFullClasspath(), newArgs);
            System.exit(0);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static boolean isOutOfDate(String currentVersion, String[] args) throws Exception
    {
        String liveRlVersion;
        String latestVitaRelease;
        try
        {
            liveRlVersion = getLiveRuneliteVersion();
            if("unknown".equals(liveRlVersion))
            {
                throw new IOException("the live RuneLite version could not be read");
            }
            latestVitaRelease = Versioning.getLatestVitaLiteReleaseTag();
        }
        catch (Exception e)
        {
            System.err.println("Warning: Could not check for updates (" + e + "). Starting VitaLite version " + currentVersion + " anyway.");
            return false;
        }
        if(!currentVersion.startsWith(liveRlVersion))
        {
            System.out.println("VitaLite version " + currentVersion + " is out of date. Latest version is " + liveRlVersion + ".");
            Static.getCliArgs().parse(args);
            new SelfUpdate().checkAndUpdate();
            System.err.println("Warning: You are running VitaLite version " + currentVersion + " but the latest version is " + liveRlVersion + ". Please update to the latest version.");
            return true;
        }
        if(!currentVersion.equals(latestVitaRelease))
        {
            System.out.println("VitaLite version " + currentVersion + " is out of date. Latest version is " + latestVitaRelease + ".");
            Static.getCliArgs().parse(args);
            SelfUpdate.showUpdateAvailableDialog(currentVersion, latestVitaRelease, true);
            System.err.println("Warning: You are running VitaLite version " + currentVersion + " but the latest version is " + latestVitaRelease + ". Please update to the latest version.");
            return true;
        }
        System.out.println("VitaLite version " + currentVersion + " is up to date.");
        return false;
    }

    private static String buildFullClasspath() throws URISyntaxException {
        String currentClasspath = System.getProperty("java.class.path");
        File sourceLocation = new File(VitaLite.class.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        String myLocation = sourceLocation.getAbsolutePath();
        if (!currentClasspath.contains(myLocation)) {
            return myLocation + File.pathSeparator + currentClasspath;
        }
        return currentClasspath;
    }

    private static boolean isSafeLaunch(String[] args)
    {
        for(String arg : args)
        {
            if(arg.equals("-safeLaunch"))
            {
                return true;
            }
        }
        return false;
    }
}

# VitaLite
VitaLite is a launcher for RuneLite that offers additional features and customization options.
- Provides access to additional GamePack functionalities
- Robust built-in API SDK for plugin development
- Builtin plugins including profiles which allows you to use your Jagex Accounts directly from the client and swap between
- Dual-layered mixin system for modifying both RuneLites classes and the GamePack
- And more

![img.png](img.png)

## Side-Loading Plugins
- **External Plugin Support:** Load and manage external plugins not available in the official RuneLite repository.
  Add your plugins to the `~\.runelite\sideloaded-plugins` folder for them to load

## General User Release

[VitaLite Launcher](https://github.com/Tonic-Box/VitaLauncher/releases)

[Client QoL User Features](./docs/FEATURES.md)

[Streamer Mode](./docs/STREAMER-MODE.md)

## Developers
[SDK Docs](./docs/SDK-DOCS.md)

[Plugin Dev Guide](./docs/EXTERNALPLUGIN.md)

[Script DSL](./docs/SCRIPT-DSL.md)

[Click Manager Docs](./docs/CLICKMANAGER.md)

[Mouse Movement](./docs/MOUSE-MOVEMENT.md)

[Profiler](./docs/PROFILER.md)

[Plugin Repo Hosting](https://github.com/Tonic-Box/VitaLitePlugins)

### Building from source
**Requirements:** Jdk 11
- Run the `syncRuneliteApi` gradle task to download the latest RuneLite API _(Only need to run Once each rev update and first time you build)_
1. Run the `buildAndPublishAll` gradle task to build the artifacts and setup the main module correctly
2. Run the `com.tonic.VitaLite` main class to launch the client

### Running the injector
The injector and the mixins are build-time code (`src/injector/java`) and are not part of the client jar. The client only applies the patches the injector produced (`src/main/resources/com/tonic/patches.zip`).

After changing a mixin, or after a RuneLite update, regenerate the patches and then launch the client as usual:
```
./gradlew generatePatches
```
To also dump the patched gamepack to a jar:
```
./gradlew generatePatches -Prsdump=C:\path\to\gamepack.jar
```
In IntelliJ the task is under `VitaLite > Tasks > build > generatePatches`.

## Contributing
1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Test thoroughly
5. Submit a pull request

## Client Command Line Options
| Option         | Type    | Description                                                                                       |
|----------------|---------|---------------------------------------------------------------------------------------------------|
| `-noPlugins`   | Boolean | Disables loading of core plugins                                                                  |
| `-min`         | Boolean | Low memory mode: turns on `-noPlugins` and `-noMusic`                                             |
| `-noMusic`     | Boolean | Prevent the loading of music and sound effects                                                    |
| `-help`        | Boolean | Displays help information about command line options                                              |
| `--jagexLogin` | String | details for logging int (sessionID:characterID:displayName)  or path to runelite credentials file |
| `--proxy`      | String  | Set a proxy server to use (e.g., ip:port or ip:port:username:password)                            |
| `-disableMouseHook` | Boolean | Disable RuneLite's mousehook rlicn DLL from being loaded or called |
| `--world`      | Integer | World to log in to                                                                                |
| `--autoEnterGame` | Boolean | Whether to enter the game automatically after logging in (default `true`; pass `--autoEnterGame false` to log in without entering the world) |
| `--targetBootstrap` | String | Run a specific RuneLite version                                                               |

Options take one or two dashes, and a value can follow as the next argument or as `--name=value`. Options VitaLite does not know are passed on to RuneLite.


## Disclaimer

VitaLite is a third-party loader for RuneLite. Use at your own risk. The developers are not responsible for any consequences resulting from the use of this software.

## [Buy me a coffee](https://ko-fi.com/tonicbox)
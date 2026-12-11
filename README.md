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

## Contributing
1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Test thoroughly
5. Submit a pull request

## Client Command Line Options
| Option         | Type    | Description                                                                                       |
|----------------|---------|---------------------------------------------------------------------------------------------------|
| `-runInjector` | Boolean | Run the injector on startup and update patch difs (for mixin development)                         |
| `--rsdump`     | String  | Path to dump the gamepack to (optional, needs `-runInjector`)                                     |
| `-noPlugins`   | Boolean | Disables loading of core plugins                                                                  |
| `-min`         | Boolean | Low memory mode: turns on `-noPlugins` and `-noMusic`                                             |
| `-noMusic`     | Boolean | Prevent the loading of music and sound effects                                                    |
| `-help`        | Boolean | Displays help information about command line options                                              |
| `--legacyLogin` | String | details for logging int (user:pass)                                                               |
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
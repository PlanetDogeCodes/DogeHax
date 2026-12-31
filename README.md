# DogeHax

A based Minecraft 1.12 utility client with modern 26.x functionality.

<img width="1279" height="701" alt="image" src="https://github.com/user-attachments/assets/caf4a453-85b4-4fa7-972c-cadbdddc4b53" />

### Disclaimer

DogeHax is not affiliated with, endorsed by, or sponsored by Mojang Studios, Microsoft, or the creators of Eaglercraft. "Minecraft" and related assets is/are a trademark of Mojang Studios. All trademarks and registered trademarks are the property of their respective owners. This project does not knowingly modify, distribute, or endorse the use of any copyrighted material in any way that is considered illegal or disallowed.

This software is provided "as is", without warranty of any kind. Most servers don't allow clients like this one so you're responsible for where you use it.

### What it Is

DogeHax is a utility client with 130+ configurable modules. Settings, keybinds and your friends list save themselves in your browser, so nothing is lost between sessions.

For DogeHax to work correctly, you need a browser with WebAssembly GC and JSPI (if JSPI is off, the page tells you how to switch it on).

### How to Use It

- **Right Shift** to open the ClickGUI. Every module config lives in there, and thanks in part to 0129qw, we have a beautiful UI you can marvel at.
- Chat commands start with `;`. For example, `;friend add <player>`, `;friend remove <player>`, `;friend list`, `;gui`, and `;credits` are all commands that can be used.
- **Config** keeps whole setups as `.dogex` files that you can export and send to others.

### The Modules

- **Combat** — KillAura, CrystalAura, AnchorAura, BedAura, Surround, AutoCity, AutoTotem, AutoArmor, AutoWeapon, BowAimbot, BowSpam, ArrowDodge, Hitboxes, Reach, Velocity, Criticals, TriggerBot, AimAssist, AntiAnvil, AntiBot, MaceKill
- **Movement** — Flight, Speed, Step, Jesus, Scaffold, ElytraFly, ElytraBoost, SafeWalk, Blink, NoPush, NoPitchLimit, Sprint, AutoJump, NoJumpDelay, AutoWalk, AirJump, AntiVoid, ClickTP, FastFall, EntityControl, FastClimb, HighJump, LongJump, Parkour, ReverseStep, Slippy, Sneak, Spider
- **Player** — NoSlow, NoFall, AutoTool, AutoEat, AutoSoup, AutoPot, FastEat, NoEntityTrace, ChestStealer, MidClickPearl, HopperDupe, AutoDrop, AutoReplenish, AntiAFK, AntiHunger, AutoClicker, AutoFish, AutoGap, AutoLog, EXPThrower, InstantRebrek, NoRotate, InvMove, AutoRespawn, FastPlace, FastBreak
- **Render** — ESP, Tracers, Chams, Trajectories, Nametags, TargetHUD, BlockESP, HoleESP, StorageESP, TunnelESP, VoidESP, LightOverlay, Freecam, InvisSee, CameraNoClip, Zoom, FullBright, Keystrokes, ArmorHUD, PotionHUD, ModuleList, Watermark, InfoHUD, ComboCounter, Breadcrumbs, Trail, LogoutSpots, EntityOwner, NoRender, NoHurtCam, NoWeather, TimeChanger, WeatherChanger, NameProtect
- **Misc** — Timer, Spammer, Nuker, VeinMiner, Excavator, StashFinder, SpawnProofer, LiquidFiller, AutoSign, MiddleClickFriend, AutoAccept, AutoBreed, AutoMount, AutoNametag, AutoShearer, EndermanLook, Notifier, PacketCanceller, PacketLogger, ServerSpoof, AntiPacketKick, ClickGUI
- **Core** — ClickGui, Config

### Building it Yourself

You need a JDK 17 or above and Python 3. Everything else is already in the tree, including the TeaVM fork the client compiles with.

```
bash scripts/build_all.sh
```
Compiles the wasm, minifies the JS, packs everything into one EPW and writes the finished client as a single HTML file.

### What's in here

- `src/game` — Minecraft 1.12 itself, the patches are marked `DogeHax:` so they're easy to find.
- `src/main/java/dev/dogehax` — the client
- `src/protocol-game` — the network protocol layer
- `src/wasm-gc-teavm` — the browser platform layer
- The rest of `src` is Eaglercraft's own loader and class-path sources. This build doesn't use them.
- `wasm_gc_teavm` — the Gradle project that packages everything
- `scripts` — the build script and the EPW tools

### Credits

- Eaglercraft: not created by me
- DogeHax created and maintained by [PlanetDoge](https://github.com/PlanetDogeCodes)
- ClickGUI by 0129qw in his own project, Toro
- GLM 5.4 for generating most of this README

### Feedback

Bugs, ideas, or questions: [Discord](https://discord.gg/Bs8drHm56S)

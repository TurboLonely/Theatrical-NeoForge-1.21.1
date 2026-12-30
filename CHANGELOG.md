# 1.0.0-alpha.28.3+mc1.21.1 (NeoForge 1.21.1)

* **Art-Net Interface & RDM restored**: Restored `UpdateArtNetInterface` C2S networking, editable `ArtNetInterfaceScreen`, `ArtNetInterfaceBlockEntity` DMX forwarding, and creative-tab registration; fixed `ArtNetManager` IP/network preservation and singleplayer thread safety, `TheatricalArtNetClient` thread safety, DMX frame deduplication, RDM subnet/universe decoding, `ArtPollReply` ports, and `ArtNetConfigurationScreen` universe ID collision / input parsing.
* **Fixture Focuser ported**: Ported `FixtureFocuser`, `FocusableFixture`, `BaseFocusableLightBlock`, `FIXTURE_FOCUSER_TARGET` data component, item model/texture, and `FresnelBlockEntity` tracking — fixing upstream's `-pan` 20 Hz packet storm, corner-offset aim, and missing `zh_cn`/`en_us` entries.
* **Networking, commands & config hardening**: Queued all packet handlers safely onto the server/client thread, added chunk-loaded / range / network-membership / bounds validation, registered missing `NotifyConsumerChange` S2C payload, fixed `TheatricalNetworkMember` `HashSet` corruption on role change, fixed `NetworkCommand` private-network sync and permission checks, and fixed `ConfigHandler` early-break bug and file handle leaks.
* **Performance & rendering fixes**: Rewrote `LightManager` to use copy-on-write primitive `Long2ObjectOpenHashMap` section indexing (eliminating 27–125× boxed map lookups per light query) and fixed dynamic light falloff math; made `BasicLightingDeskBlockEntity` dirty-flag synced with float fade accumulators (eliminating 20 Hz idle NBT broadcasts); moved raytracing strictly client-side; fixed NeoForge `ModelEvent.RegisterAdditional` / `RenderLevelStageEvent` registration; removed `@Debug(export = true)` mixin dump and updated mixins to `JAVA_21`.
* **Block & GUI fixes**: Fixed `LEDPanelBlock` floor placement and `destroy()`, `UpdateFixturePosition` persistence, `GenericManualPanTiltScreen` ESC cancel behavior, `PipeBlock`/`TrussBlock`/`TankTrapBlock` shape caching and placement updates, and `artneti.lastReceived` `%s` format specifier.

# 1.20.2-alpha.28

* Fix some UI's having the wrong titles etc (for real)
* Fix a bug where sometimes models for fixtures wouldn't load properly when other mods were installed.

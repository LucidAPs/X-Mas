# X-Mas

Plant a magic Christmas tree, contribute materials to upgrade it, and collect the presents that appear beneath it.

## Install on Paper 26.3

1. Run Paper 26.3 with Java 25.
2. Install the Spigot/Paper edition of [PacketEvents 2.14.0](https://github.com/retrooper/packetevents/releases/tag/v2.14.0) in `plugins/`.
3. Place `xmas-3.1.jar` in the same directory and restart the server.

Build the plugin from source with `mvn clean package` using JDK 25. The release JAR is `target/xmas-3.1.jar`.

## Play

Craft a Christmas Crystal from an emerald surrounded by four diamonds in a cross. Use the crystal on a spruce sapling, then right-click the tree with the requested materials. Right-click again after paying the final requirement to grow the tree. Open a present by right-clicking or breaking its gift head.

Administrators with `xmas.admin` can use `/xmas help`, `/xmas give <player>`, `/xmas gifts`, `/xmas addhand`, `/xmas reload`, and `/xmas end`. On new installations the event stays active until an administrator ends it or sets and enables a holiday deadline.

## Upgrade from 3.0

Keep the existing `plugins/X-Mas/` directory. The plugin reads existing trees, outstanding upgrade requirements, queued presents, and material or Base64-encoded custom rewards. Trees removed by the old shutdown routine are restored when their chunks load and their footprint is clear.

Check `core.plugin-enabled` and `core.holiday-ends` in an existing config. To reopen an expired event, set `core.plugin-enabled` to `true`, disable auto-end or set a future deadline, and run `/xmas reload`.

New presents carry a persistent tree ID. Older gift heads have only a texture, which players can also use for decorations. They remain ordinary heads after upgrading.

[Plugin listing](https://www.spigotmc.org/resources/x-mas-upgradeable-christmas-tree-event-updated.121040/)

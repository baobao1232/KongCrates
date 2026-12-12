# KongCrates 0.1.0
Original crate plugin for Paper. Java 21, Maven, Paper API 1.21.
Build: `mvn clean package`. Copy target/KongCrates-0.1.0.jar into plugins and restart.
## Quick start
- /kc create <id> — create a crate (default diamond reward).
- /kc bind <id> — look at a block to bind it.
- /kc give <player> <id> [amount] — give physical keys.
- Left click bound block to preview; right click to open.
- /kc preview <id>, /kc open <id>, /kc list.
- /kc unbind — remove targeted binding.
- /kc reload — reload config.yml.
Admin commands require kongcrates.admin; opening requires kongcrates.use.
Rewards are configured in config.yml with material, amount and positive relative weight. Up to 54 rewards per crate. Keys are identified by PDC. Full inventories cause overflow items to drop on the ground.
This is an initial implementation, not a production-tested release. Remote opening is enabled. GUI editor, virtual keys, database and 3D animations are not implemented yet. Paper 1.21+ is the compatibility target, not a verified version matrix.

// /fracture <action> [option] [value] — optional shortcuts. Everything is also in the menu.
import { CommandPermissionLevel, CustomCommandParamType, CustomCommandStatus, system } from "@minecraft/server";
import { MODES, PLUGINS } from "./data.js";
import { addCoins, claimDaily } from "./economy.js";
import { freeKey } from "./extras.js";
import { main } from "./menu.js";
import { preset, revive, setRunner, toggle } from "./modes.js";
import { use } from "./powers.js";
import { idByName, profile } from "./store.js";
import { claim, goHome, goSpawn, setHome, setSpawn, togglePlugin, unclaim } from "./world.js";
import { bad, COIN, good, isOp, NS } from "./util.js";

const PLAYER = {
  menu: (p) => main(p),
  ability: (p, o) => use(p, o === "2" ? 2 : 1),
  daily: (p) => claimDaily(p),
  key: (p) => freeKey(p),
  claim: (p) => claim(p),
  unclaim: (p) => unclaim(p),
  spawn: (p) => goSpawn(p),
  home: (p, o) => goHome(p, o || "home"),
  sethome: (p, o) => setHome(p, o || "home"),
  coins: (p) => good(p, `You have ${profile(p).coins} ${COIN}.`),
};
const ADMIN = {
  mode: (p, o, v) => (MODES[o] ? toggle(o, v === "off" ? false : v === "on" ? true : undefined) : "Modes: " + Object.keys(MODES).join(", ")),
  preset: (p, o) => preset(o),
  plugin: (p, o, v) => (PLUGINS[o] ? (togglePlugin(o, v === "off" ? false : v === "on" ? true : undefined), null) : "Plugins: " + Object.keys(PLUGINS).join(", ")),
  givecoins: (p, o, v) => { const id = idByName(o); if (!id) return "Nobody called " + o; addCoins(id, Number(v) || 0); return null; },
  revive: (p, o) => revive(p, o),
  runner: (p, o, v) => setRunner(o, v !== "off"),
  setspawn: (p) => setSpawn(p),
};

function run(origin, action, option, value) {
  const p = origin.sourceEntity;
  if (p?.typeId !== "minecraft:player") return { status: CustomCommandStatus.Failure, message: "Only players can use /fracture." };
  const fn = PLAYER[action] ?? ADMIN[action];
  if (!fn) return { status: CustomCommandStatus.Failure, message: "Unknown action." };
  if (ADMIN[action] && !isOp(p)) return { status: CustomCommandStatus.Failure, message: "Only operators can do that." };
  system.run(() => {
    try {
      const err = fn(p, option ?? "", value ?? "");
      if (typeof err === "string") bad(p, err);
    } catch (e) { bad(p, "Error: " + e); }
  });
  return { status: CustomCommandStatus.Success };
}

export function registerCommands(startup) {
  const reg = startup.customCommandRegistry;
  reg.registerEnum(`${NS}:action`, [...Object.keys(PLAYER), ...Object.keys(ADMIN)]);
  reg.registerCommand(
    {
      name: `${NS}:fracture`,
      description: "Fracture SMP: menu, abilities and shortcuts",
      permissionLevel: CommandPermissionLevel.Any,
      cheatsRequired: false,
      mandatoryParameters: [{ name: `${NS}:action`, type: CustomCommandParamType.Enum }],
      optionalParameters: [
        { name: "option", type: CustomCommandParamType.String },
        { name: "value", type: CustomCommandParamType.String },
      ],
    },
    run,
  );
  reg.registerCommand(
    { name: `${NS}:fm`, description: "Open the Fracture menu", permissionLevel: CommandPermissionLevel.Any, cheatsRequired: false },
    (origin) => run(origin, "menu"),
  );
}

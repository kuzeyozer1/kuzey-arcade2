=====================================================================
              FRACTURE SMP BEDROCK SERVER - HOW TO USE IT
=====================================================================

WHAT IS THIS?
-------------
This folder is a Minecraft Bedrock server: a world that keeps running
on your computer so you and your friends can join it at the same time,
from any device (iPad, Android, iPhone, Windows PC).
The Fracture SMP add-on (by Kuzey Arcade) is already installed in it.

WHAT YOU NEED
-------------
- A Windows 10 or 11 PC. The server runs on the PC.
  (It does not run on an iPad, phone, Xbox or Mac.)
- An internet connection for the first start.
- The PC must stay on while people are playing.


=====================================================================
 PART 1 - START THE SERVER (on the PC)
=====================================================================

STEP 1: Unzip the folder
  Right-click "Fracture-Bedrock-Server.zip" > "Extract All..." > "Extract".
  Put the folder somewhere easy to find, like your Desktop.
  Do NOT run it from inside the zip, it will not work there.

STEP 2: Double-click "start.bat"
  A black window opens. This window IS the server.
  If Windows shows a blue box "Windows protected your PC":
    click "More info", then "Run anyway".
  (Windows shows this for every file downloaded from the internet.)

STEP 3: Agree to the rules (only the first time)
  The window asks: "Do you agree? Type Y and press Enter".
  Type Y and press Enter. This means you accept Minecraft's EULA
  (the rules for running a server).

STEP 4: Wait for the download (only the first time)
  The server program is downloaded from minecraft.net (about 100 MB).
  This takes 1 to 5 minutes, depending on your internet.
  The next times, it starts right away.

STEP 5: Allow it through the firewall
  Windows may ask "Allow bedrock_server to communicate on these networks?"
  Tick "Private networks" and click "Allow access".
  If you click Cancel, other devices will not be able to join.

STEP 6: Wait for "Server started."
  When you see the line  "Server started."  the server is ready.
  KEEP THIS WINDOW OPEN. Closing it turns the server off.


=====================================================================
 PART 2 - JOIN THE SERVER
=====================================================================

First, find the PC's address (its "IP"):
  1. On the PC, press the Windows key, type  cmd  and press Enter.
  2. In the window that opens, type  ipconfig  and press Enter.
  3. Look for the line "IPv4 Address". It looks like 192.168.1.25
     Write it down: this is the server's address.

On the same PC:
  Minecraft > Play > Servers tab > "Add Server" (scroll down)
    Server Name:    Fracture SMP  (any name you like)
    Server Address: 127.0.0.1
    Port:           19132
  Press "Save", then tap the server to join.

On an iPad, phone or other PC on the SAME Wi-Fi:
  Minecraft > Play > Servers tab > "Add Server"
    Server Name:    Fracture SMP
    Server Address: the IPv4 address from above (like 192.168.1.25)
    Port:           19132
  Press "Save" and join.
  Tip: it may also show up by itself in the "Friends" tab under "LAN Games".

The first time someone joins, Minecraft asks to download the server's
resource pack. Say YES ("Download & Join"): that is the Fracture add-on
(its item textures). Nobody needs to install anything themselves.

Friends from OTHER houses (not on your Wi-Fi):
  The easiest free way is playit.gg:
  1. On the PC, go to https://playit.gg , download it and install it.
  2. Open it and follow the setup. When it asks for the tunnel type,
     choose "Minecraft Bedrock".
  3. It gives you an address and a port (for example
     something.at.ply.gg and 12345).
  4. Your friends use THAT address and port in "Add Server".
  playit.gg must be running on the PC at the same time as the server.


=====================================================================
 PART 3 - USING THE SERVER
=====================================================================

Typing commands in the server window:
  Click inside the black window, type a command (without "/") and
  press Enter. Useful ones:

  op YourGamertag       Makes you an admin (do this first!)
                        Your gamertag is your Xbox / Minecraft name.
  deop Name             Removes admin from someone
  kick Name             Kicks a player out
  say Hello!            Sends a message to everyone
  list                  Shows who is online
  stop                  Saves the world and turns the server off

ALWAYS use "stop" to turn the server off. Closing the window with the X
can lose the last few minutes of the world.

Starting it again later: just double-click start.bat again.


=====================================================================
 PART 4 - CHANGING SETTINGS
=====================================================================

1. Turn the server off (type  stop ).
2. Right-click "server.properties" > "Open with" > "Notepad".
3. Change a line, for example:
     gamemode=survival     (survival, creative or adventure)
     difficulty=normal     (peaceful, easy, normal or hard)
     max-players=10        (how many people can join)
     allow-cheats=true     (commands and command blocks; keep true)
     server-name=Fracture SMP   (the name shown in the list)
4. Save (Ctrl + S) and start the server again.

The world is saved in the folder "worlds\Fracture SMP".
To back it up, copy that folder somewhere safe while the server is off.
To start a brand-new world, turn the server off, delete everything inside
"worlds\Fracture SMP" EXCEPT the two files
"world_behavior_packs.json" and "world_resource_packs.json"
(they turn the add-on on), and start again.


=====================================================================
 PART 5 - WHEN MINECRAFT UPDATES
=====================================================================

When Minecraft updates on your devices, the server must update too,
or you will see "Outdated server" when you try to join.

1. Turn the server off (type  stop ).
2. Delete the file "bedrock_server.exe" (only that file).
3. Double-click start.bat. It downloads the newest server and
   keeps your world, settings and the add-on.


=====================================================================
 PART 6 - PLAYING FRACTURE SMP
=====================================================================

Everyone gets a "Fracture Menu" book when they join. Hold it and use it
(PC: right-click; phone/iPad: tap and hold; Xbox: LT) to open the menu.
Lost it? Type  /fracture menu  or  /fm  in chat.

FIRST: make yourself admin. In the server window type:
  op YourGamertag
Then open the menu > Admin > Presets and pick one, for example
"Classic Lifesteal" or "Gem SMP". Or turn single modes on in
Admin > SMP Modes. Modes can be mixed.

The 12 SMP modes:
  Lifesteal, Last Life, One Heart, Gem Powers, Glitch Powers,
  Elemental SMP, Orbital Wars, Mace Wars, Bounty Hunters,
  Random Items, Manhunt, Trust Teams

Powers (Gem, Glitch, Element): hold your power item and use it for
ability 1. Sneak (crouch) + use for ability 2.

In the menu everyone can also find: Kits (18), the Shop, the Daily
reward and Quests, Achievements, Bounties, Leaderboards, Land Claims,
Clans, the Auction House, Crates, the Legendary Forge (6 weapons, only
one of each on the server), the Recipe Book, Homes and Teleport, Trust,
and How to Play.

Admins can turn server plugins on and off in Admin > Server Plugins:
  Land Claims, Clans, Auction House, Crates, Legendary Weapons,
  Vein Miner, Timber, Player Heads, Homes and Kits.

Chat shortcuts (optional):
  /fracture ability 1      /fracture ability 2
  /fracture daily          /fracture key (free crate key)
  /fracture claim          /fracture unclaim
  /fracture spawn          /fracture home     /fracture sethome
  Admins: /fracture mode lifesteal on   /fracture preset gems
          /fracture plugin claims off   /fracture givecoins Name 500

More help: https://kuzeyarcade.fun/fracture/

=====================================================================
 PROBLEMS?
=====================================================================

"Unable to connect to world"
  - Is the black window open and does it say "Server started."?
  - Is the device on the same Wi-Fi as the PC?
  - Did you type the address and port 19132 exactly?
  - Windows Firewall: press Windows key, type "Allow an app through
    Windows Firewall", click "Change settings", find bedrock_server
    and tick "Private". Then try again.

"Outdated server" or "Outdated client"
  - The server and the game are different versions. See PART 5,
    and make sure the game on every device is updated too.

The window closes by itself right away
  - Make sure you unzipped the folder first (STEP 1).
  - Run start.bat again and read the last message before it closes.

"The download did not work"
  - Check the internet connection and run start.bat again.

"Port 19132 may be in use"
  - The server is already running in another window, or Minecraft
    itself is using the port. Close the other window and try again.

It asks to download a pack, and saying "No" kicks you out
  - That is normal: the server needs the Fracture add-on to play.
    Join again and choose "Download & Join" (or "Yes").

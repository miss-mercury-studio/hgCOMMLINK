# Changelog

All notable changes to hgCOMMLINK. The newest release is first. The app shows this file under **What's new**, so keep entries to one short line, written for players, not developers.

Format: `## [version] - date`, then `### Added`, `### Changed` or `### Fixed`, then one `-` line per change. Put work in progress under `## [Unreleased]`; it is not shown in the app until it is given a version.

## [Unreleased]

## [0.5.0] - 2026-12-16

### Added
- **Custom data kept in a subfolder of your characters folder is now read.** A folder with a manifest, such as a campaign pack, is found by the settings that use it, as when its files sit loose beside the characters.
- **The Magic tab shows your drain resistance dice under your tradition, and the dice to cast each spell under the spell.**
- **The creation review now checks vehicles and drones: it stops you finishing with a vehicle or mod over the availability limit, or more mod slots used than the vehicle has.**
- **Copy a character for Roll20 from the character menu, then paste it into the Chummer Import box on the Shadowrun 5e sheet in your Roll20 game.** It carries your attributes, skills, qualities, spells and condition monitors; gear, weapons, armor and vehicles are not included yet.
- **You can fetter a spirit from its edit sheet: it costs karma (its Force times 3), takes one point off Magic while fettered, only one spirit can be fettered, and the karma entry can be undone.**
- **A finished magician can learn spells and preparations with karma from the Magic tab.**
- **Matrix initiative is now shown.** It is Intuition plus the Data Processing of your active commlink (or an A.I.'s home node), with the dice for cold sim and hot sim, on the Overview next to the astral initiative. Choose which commlink is active with Make active on its card, on the Gear tab or inside an implant on the Ware tab.
- **You can export a character sheet as a web page.** Open the character, choose Export sheet (HTML) in the menu, and save or share the page. Open it in a browser to read it or print it to PDF.
- **Commlinks and cyberdecks on the Gear tab show their Matrix figures.** Device rating, Attack, Sleaze, Data Processing and Firewall appear on the card, and again in the item's sheet and for devices plugged into it.
- **Weapons show their attack dice pool.** It is your skill's pool plus bonus dice for that weapon or kind of weapon, and +2 when a specialization fits. Wireless and smartlink dice are not counted yet.
- **Tap initiative, a condition monitor, soak or a limit on the Stats tab to see how it is made up.** The parts are listed one by one with the total at the foot. Armor and dice pools are not covered yet.
- **Looted items in career.** When you buy gear, a weapon, armor or a vehicle, choose Looted (¥0) to add it for free. It is logged as looted and does not need the nuyen.
- **The Paragon quality now works: pick a paragon and it is listed on the Qualities tab with its choices, and a mentor spirit has a Mentor's Mask switch.**
- **A character in creation is now stopped from finishing when cyberware or bioware uses more capacity than the item has, or is at a grade the settings ban, as Chummer does.** The review names the items.
- **A character in creation is now stopped from finishing when an active skill has more than one specialization, as Chummer does.**
- **A character in creation is now stopped from finishing when a contact is worth more than 7 points, as Chummer does.** With Friends in High Places, contacts of connection 8 or more may go higher, up to four times Charisma in all.
- **The Restricted Gear quality now works in creation.** An item over the availability limit can be bought while you have a free slot of a high enough availability, one slot per item and per piece of gear. The buy sheet says when an item uses a slot or cannot be bought.
- **An implanted Cyberdeck or Commlink can hold a deck or commlink.** Open the implant from the Ware tab and tap + Gear to buy one into it. It is listed in the implant, can be switched off, sold or removed, and goes with the implant if that is sold. It costs no essence. Cybereyes and Cyberears can hold sensors up to their capacity, and a held deck shows its Matrix figures.

### Changed
- **A car, bike or other vehicle that is not a drone now counts its mod slots by kind (Powertrain, Protection, Weapons, Body, Electromagnetic, Cosmetic), as Rigger 5 does, and flags any kind that is over its limit.** Drones still show one pool of slots.
- **In career, adept powers can no longer be added, changed or removed for free.** Their controls are hidden until karma costs are built; log the karma on the Overview. A learned A.I. program can no longer be removed for free either.
- **A technomancer in career can compile another sprite after reaching the registered limit; it is added unregistered, and you can register it once there is room.**
- **Opening a character that uses one of Chummer's own settings profiles with custom data (such as Sum-to-Ten Improved or the German data) no longer has a long first wait.** The adjusted game data now comes with the app. The app is a few MB larger.
- **An A.I. no longer shows a Physical limit taken from Body and Strength.** It shows 0 until it has a vehicle as its home node, as Chummer does.
- **Tap a cyberware or bioware item to manage it in its own sheet.** Change its grade and rating (creation) or upgrade it (career), see and add its plug-ins (each opens its own sheet), and sell or remove it, all in one place instead of buttons on the card.

### Fixed
- **Infected qualities now give their critter powers, and the bonuses of a few more qualities and items are applied** (extra nuyen, free knowledge skill points, spell and attribute karma costs, availability). Fewer entries say "not applied yet".
- **Cyberware suites now come with all their parts: the left and right limbs are installed on the right side, and the Reflex Recorders come with their skills.**
- **Cyberware and bioware that give a bonus as a pair, such as Cyberfins, Skates and Hand Webbing, now give it once both sides are installed, and lose it when one is removed.**
- **The creation review adds up an item's availability with the parts fitted to it.** A part whose availability starts with "+" raises the item's number, and a part with its own availability needs a slot of its own.

## [0.4.0] - 2026-12-02

### Added
- **The Stats tab has a Portrait section, closed until you open it, that shows your character's portrait.**
- **Characters with a portrait show it in the character list.**
- **The Gear tab lists your drugs under their own heading.**
- **The Life tab shows your character's notes, and you can write or change them there.**
- **Characters kept in app storage are included in your phone's backup, so they come back on a new phone.** If the app can no longer use the folder you chose, such as after a restore, it asks you to choose it again.
- **The app warns when characters are kept in app storage, and moves them for you when you choose a folder.**
- **New players are asked to choose a folder for their characters when they first open the app.**
- **Back up all your characters to one zip from Manage storage in the menu, and share or save it anywhere.**
- **Restore characters from a backup zip, from Manage storage in the menu or by opening the zip with the app.**

### Changed
- **The Stats tab is reordered and every section can be folded.** Damage and Vitals come first, then Attributes, Limits and Dice pools, with Career (karma, nuyen, the log) and the Portrait below; a character in creation keeps its points, karma and nuyen on top. A folded section still shows its key numbers, and the number prefixes on the section titles are gone.
- **Weapon mount add-ons are no longer offered as vehicle mods.** Blow-Away Panel, Pop-Out, the Expanded Ammunition Bays and the Ammo Bin belong to a weapon mount, which the app cannot build yet, and some are priced from the mount.

### Fixed
- **Creation reports characters with too many attributes at their maximum, and unbalanced metagenic qualities.** Both are now problems that stop finishing, as in Chummer.
- **Creation tells you when a character has spent more free attribute, special attribute, skill or skill group points than the priorities give.** It is shown as a problem and the character cannot be finished until it is fixed, as in Chummer.
- **The Karma card in creation lists everything you spent karma on.** Skill groups, knowledge skills, spells, complex forms and the rest were counted in the total but missing from the list, so the rows did not add up.
- **Commlinks and other gear that comes with parts can be bought.** The MCT-3500 and the other commlinks were missing from the gear list; they now come with their Commlink Functionality, like the ones Chummer makes.
- **Commlinks take plug-ins again.** + Plug-in on a commlink such as the MCT-3500 said "Nothing fits"; it now offers gear, as Chummer does.

## [0.3.0] - 2026-11-27

### Added
- **Vehicles and drones have their own sheet.** Tap a vehicle on Gear to see its mods and gear, take off or sell what you added, or sell the whole vehicle.
- **Buy mods and gear for a vehicle or drone.** Only mods that fit that vehicle are offered, priced from its own figures, with the mod slots they use.
- **Vehicle figures include the fitted mods.** Handling, Speed, Acceleration, Armor, Sensor, Pilot, Body and Seats show the totals, and the vehicle sheet lists what changed. Tires, speed and armor upgrades and drone upgrades all count.
- **Drone arms and legs take cyberware.** Tap + Ware on a limb and pick from what is made for it. It uses the limb's capacity and costs nuyen only. It belongs to the drone, so your essence is not touched.
- **Drone limbs show Strength and Agility.** Strength is the drone's Body and Agility its Pilot. Customized Strength and Customized Agility raise them, up to double.
- **Some drone ware asks a question.** Cyberlimb Optimization asks which of your skills, and a custom cyberfinger asks what it is for.

### Changed
- **Rating and quantity have − and + buttons.** In every buy dialog the number is labelled with its range, and you can still type it.
- **Prices read as money in the buy lists and dialogs.** Your nuyen shows as ¥117,675, armor mods show their price in the list, and a weapon accessory shows its real price for that weapon instead of "Weapon Cost".

### Fixed
- **Loaded ammo stays in its clip.** Merge folded loaded rounds back into a loose stack, and removing loaded ammo left the clip counting rounds, so a full clip read "Empty". Loaded stacks now show as Loaded, Merge and bought ammo leave them alone, and removing them empties the clip.
- **To fix a clip that already says "Ammo missing", tap Unload on it, then Load it again.** The rounds were lost with the ammo, so Unload only clears the clip. Reload from your ammo and it works as normal.
- **Vehicle mods whose price depends on the vehicle count toward your nuyen.** Drone upgrades and other mods priced from Handling, Speed or Armor were being counted as free.
- **Characters saved by very old Chummer versions show the right attributes.** They were showing 1 or 2 too high.
- **Nuyen shows as money.** A balance like 2702.7799999997 now reads ¥2,702.78, with thousands separators.
- **An A.I.'s physical attributes show 0.** Strength, Agility, Reaction and Body were showing 1, which also threw off anything worked out from them.
- **An A.I.'s sheet leaves off attributes it cannot have.** Strength, Agility, Reaction and Body no longer show as a row of zeros.
- **Chummer's built-in Full House profile loads its custom data.** Its four stealth errata folders were being skipped, so characters using it could show wrong numbers.

## [0.2.0] - 2026-11-25

### Added
- **Use another Chummer version.** Menu > Game data: Get Chummer, then Choose zip or folder. You can go back to the built-in version any time.
- **Game data shows what you are using.** Version, nightly or stable, and Verified or Unverified. Unverified data adds a warning on character sheets.
- **Warning when desktop Chummer won't open a character.** Shown on the sheet, and sharing asks first.
- **Armor can be worn and taken off.** Tap an armor on Gear to wear it, switch or sell its mods and gear, or sell it.
- **Armor sets.** Group armor into named sets, and wear or take off a whole set at once.
- **Gear with plug-ins has its own sheet.** Tap a Fake SIN or a drug to see what is in it, switch parts on or off, sell or remove them, or plug in more. A Fake License asks which license it is.
- **Merge gear stacks.** Identical gear on separate lines gets a Merge button.

### Changed
- **Sell at any percent.** The sell box starts at 50 and goes from 0 to 9999.99, like desktop Chummer.

### Fixed
- **Armor mod list only shows mods that fit.** No more Custom Fit or mods made for other armor.
- **Buying ammo adds to your existing stack.** It asks which weapon type, and undo takes back only that purchase.
- **Gear shows what it is for.** Ammo reads like "Regular Ammo (Heavy Pistols)", so stacks are not mistaken for duplicates.
- **A refused gear purchase says why,** such as availability, not just "Not enough nuyen".
- **Buy and Cancel text stays full size.**
- **An A.I. can no longer be given cyberware or bioware.** Desktop Chummer hung loading one. The Ware tab is hidden for an A.I.

## [0.1.5] - 2026-11-24

### Added
- **Weapon sheet.** Tap a gun on Gear, then Manage: see, load, switch, top up and unload its clips, and spend rounds as you fire.
- **Weapon accessories can be managed.** Switch one off, sell it in career, or take it back in creation.
- **Spare Clips add clip slots.** Selling or removing one gives back its rounds.
- **Weapons show their loaded ammo.** Damage and AP include its bonus.
- **Edit cyberware and bioware in creation.** Change grade or rating without buying again.
- **Upgrade cyberware and bioware in career.** Pay only the difference; the log can undo it.

### Changed
- **Long character names fit the title bar.**
- **Gear and Ware tabs are easier to read.** Items are cards under their own headings.

### Fixed
- **Deleting a character's file while it is open is handled.** The app offers to save it again or close it.
- **The app returns to your character and tab** after Android closes it in the background.
- **Accessories are only offered for weapons they fit.**
- **Flechette weapons use the right figures** with flechette ammunition.
- **The character list updates when you go back to it.**
- **Nothing gets cut off** on small screens or with a larger font.
- **New character works again.** It failed in 0.1.4.

## [0.1.4] - 2026-11-24

### Added
- **The character list reloads when you return to the app.**
- **Lifestyles can be added and removed.** The cost comes out of your nuyen.

### Changed
- **Built-in game data is now Chummer's stable release (5.226.0).**

## [0.1.3] - 2026-11-24

### Added
- **Crash reports.** After a crash you can report it on GitHub or share it. It never contains your characters.
- **Report a problem** and **Send feedback** in the menu.

### Fixed
- **Exceptional Attribute on Magic** now shows 7 everywhere, and other attributes raised past their maximum too (#1).

## [0.1.2] - 2026-11-24

### Fixed
- **Skill group ranks show at once.**
- **Skill groups lock the way Chummer's do.**
- **Buying a first rank no longer moves the skill.**
- **Starting nuyen** is spendable as soon as the character is made.

## [0.1.1] - 2026-11-24

First release built and signed by the release process.

### Added
- **What's new** in the menu.
- Releases are signed with a permanent key, so updates keep your characters.

### Fixed
- **Skills with no name** now show their names.
- **Crash when scrolling the skill list.**

## [0.1.0] - 2026-11-22

The first working build. Not released.

### Added
- **Open, edit and save Chummer 5 characters** with nothing lost.
- **Character sheet** for one hand: stats, skills, magic, gear, ware, life and qualities.
- **Create characters** with Karma, Priority and Sum-to-Ten, with a live ledger and a review step.
- **Metatypes, critters, spirits, shapeshifters, metasapients and A.I.s.**
- **Career advancement** with a karma and nuyen log and undo.
- **Magic and resonance:** spells, foci, spirits, sprites, initiation and submersion.
- **Gear, ware and vehicles,** with essence and selling.
- **House rules:** per-character settings and custom data folders.

### Changed
- The game data is Chummer's own, read by a smaller Kotlin rules engine.

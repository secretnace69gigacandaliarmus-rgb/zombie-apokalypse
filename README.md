# Zombie Apokalypse – Forge 1.20.1

**Download:** [Releases → neueste Version](../../releases/latest) → die `.jar` bei *Assets* herunterladen
und in den `mods`-Ordner legen (Minecraft 1.20.1 mit Forge 47.x). Fertig.

Eine Zombie-Apokalypse mit **richtig schlauen Zombies**. Alle normalen Zombies, Wüstenzombies und
Zombiedorfbewohner bekommen ein eigenes Gehirn: Sie jagen dich wie echte Spieler, arbeiten im Team,
rüsten sich selbst aus – und werden mit der Zeit immer schlauer und passen sich an **deine** Spielweise an.

## Was die Zombies können

**Bewegung wie ein Spieler**
- **Sprinten** und Sprung-Sprints über Lücken (Parkour)
- **Wände hochklettern**, sich über Kanten ziehen
- **Säulen bauen** (springen + Block drunter), **Treppen hochbauen**, **Brücken** über Schluchten und Wasser
- **Graben**: Tunnel durch Wände, Treppen nach unten, senkrecht runter – mit Rissen im Block und Klopfgeräuschen
- Türen öffnen, Zauntore öffnen, bei **Eisentüren den Knopf oder Hebel daneben drücken** (sonst abbauen), schwimmen statt ertrinken
- **Wassereimer-Trick** bei tiefen Stürzen
- Sie planen **ganze Türme und Brücken am Stück** und kombinieren Brückenbau mit Sprint-Sprüngen
- Stehen sie draußen vor deiner Mauer, merken sie, dass das nicht reicht, und **graben oder sprengen sich durch**

Dafür hat jeder Zombie eine eigene Wegsuche, die Laufen, Graben, Bauen, Klettern und Springen kombiniert
und den schnellsten Weg zu dir findet – egal ob du **tief unter der Erde** oder **oben auf einem Turm** bist.

**Finden & Verfolgen**
- Sehen (größere Sichtweite), **riechen durch Wände**, **hören** (Graben, Bauen, Kämpfen, Schritte, Explosionen)
- **Fährten lesen**: Sie folgen deiner Spur durch Höhlen und Tunnel
- **Trupp-Funk**: Wer dich sieht, alarmiert die anderen
- **Abfangen**: Sie laufen dahin, wo du gleich sein wirst
- **Enderperlen verfolgen**: Sie schauen deiner Perle hinterher und wissen, wo du landest
- **Lautlos anschleichen**: Solange du nicht hinsiehst, stöhnen sie nicht und machen keine Schritte
- **Deine Basis**: Sobald sie wissen, wo du wohnst (Bett oder Basis), ziehen sie dorthin und belagern sie
- **Nether**: Gehst du durchs Portal, folgen sie dir. Hast du das Portal kaputt gemacht, zünden sie es neu an –
  oder bauen aus 10 Obsidian ein **eigenes Portal** und entzünden es mit einem Feuerzeug
  (Obsidian holen sie sich wie du: mit einer Diamantspitzhacke – oder aus deinen Truhen)

**Kampf**
- Waffen-Abklingzeit wie bei Spielern, **Sprung-Krits**, Sprint-Rückstoß
- **Schilde** hochnehmen, wenn du mit dem Bogen zielst oder zuschlagen willst
- Im **Zickzack** auf dich zu, wenn sie keinen Schild haben
- **Bögen** (sie sammeln sogar deine verschossenen Pfeile ein) und **Enderperlen**
- Gegen starke Spieler warten sie auf **Verstärkung** und greifen dann **von mehreren Seiten** an
- **Reichweite wie ein Spieler** (ab Stufe 6): Sie schlagen auch nach unten, z. B. in deine Grube
- **Äxte gegen Schilde**: Blockst du mit dem Schild, holen sie die Axt raus und schalten ihn aus
- **PvP-Ausweichen**: Zwischen zwei Schlägen kreisen sie seitlich um dich, kurz vorm nächsten Schlag springen sie rein
- **Blut wittern**: Hast du wenig Leben oder isst gerade, greifen alle sofort an – kein Abwarten mehr
- **Türme einreißen**: Stehst du oben auf einer Säule, schlagen sie dir den Block unter den Füßen weg
- **Todeszonen meiden**: Sterben an einer Stelle (Engpass, Falle) viele Zombies, suchen sie einen anderen Weg – notfalls graben sie
- **Wettrüsten**: Trägst du starke Rüstung, holen sie sich früher Diamanten
- Bei wenig Leben: zurückziehen und essen
- Sie fliehen vor aufblähenden Creepern und gezündetem TNT

**TNT & Belagerung**
- Der **Sprengmeister** jagt Creeper für Schwarzpulver (zuschlagen und weg, bevor er explodiert!),
  sammelt Sand und **craftet TNT**
- Bist du eingemauert, wird **TNT an die Wand gelegt**, angezündet, alle gehen in Deckung – dann stürmen sie rein
- Sie zerstören Fackeln, damit es dunkel wird

**Selbst ausrüsten & Team**
- Bäume fällen → Bretter → Werkbank → Holzspitzhacke → Stein → Ofen → **Eisen schmelzen** → Eisenwerkzeug & Eisenrüstung → Diamanten
- Sie **stellen Werkbank und Ofen sichtbar auf** und packen sie danach wieder ein
- **Erze abbauen** (ganze Adern), auf Erzsuche nach unten graben
- **Rollen im Trupp**: Gräber, Baumeister, Jäger, Sprengmeister, Schmied, Schildträger
- Der **Schmied** schmiedet Rüstung für die schlechtest ausgerüsteten Kameraden und **bringt sie ihnen**;
  Gräber liefern ihm Eisen und Diamanten
- **Truhen plündern** (Barren, Diamanten, Waffen, Rüstung, TNT, Perlen, Essen …)
- Wenn sie sterben, lassen sie alles fallen, was sie gesammelt haben

## Sie werden schlauer (Stufe 1–10) – der Timer

Die Zombies starten auf Stufe 3 und werden **alle 30 Minuten Spielzeit eine Stufe schlauer**
(Stufe 10 nach 3,5 Stunden). Oben am Bildschirm läuft ein **Timer** mit dem Countdown bis zur nächsten Stufe.
Der Timer läuft nur, solange jemand online ist. Wenn du Zombies tötest oder von ihnen getötet wirst, geht es etwas schneller.

- `/apokalypse timer 20` → alle 20 Minuten eine Stufe (1–600 Minuten)
- `/apokalypse timer aus` / `an` → Timer-Anzeige aus- oder einblenden
- `/apokalypse timer` → zeigt die Einstellung und wie lange es noch dauert

| Stufe | Neu |
|---|---|
| 1–2 | Sprinten, Türen, Aufheben, Graben, Klettern, Hören |
| 3 | Säulen & Brücken, Fährten, Werkzeug craften, Team ausrüsten, Sprung-Krits |
| 4 | Eisen schmelzen, Schilde, Parkour, Blut wittern |
| 5 | TNT, Creeper jagen, Truhen plündern, Bögen, Äxte gegen Schilde, Türme einreißen, Wettrüsten |
| 6 | Portale benutzen, Wassereimer-Trick, Flankieren, Licht zerstören, Knöpfe & Hebel, PvP-Ausweichen |
| 7 | Diamanten, eigene Portale bauen, lautlos anschleichen, Todeszonen meiden, Enderperlen verfolgen |
| 8+ | Enderperlen werfen, Weg abschneiden, deine Basis belagern |

## Sie lernen deine Spielweise

Die Zombies beobachten, **wie** du spielst, und stellen sich darauf ein – du bekommst eine Nachricht, wenn sie
etwas Neues gelernt haben:

- **Bogen** → Schilde, Zickzack, Pfeile einsammeln und zurückschießen
- **Nahkampf** → nur noch in Gruppen angreifen, schwere Rüstung, blocken
- **Unter der Erde verstecken** → mehr Gräber, besseres Gehör, schneller graben
- **Türme** → Baumeister, mehr Blöcke, schneller klettern, Bögen
- **Basis mit Mauern** → Sprengmeister, mehr TNT, Lichter löschen
- **Wegrennen** → schneller sprinten, Weg abschneiden, Enderperlen
- **Fallen** → sie merken sich, wo andere gestorben sind
- **Nether-Flucht** → Obsidian und Feuerzeuge horten
- **Wasser** → Brücken bauen, schneller schwimmen
- **Schild** → Äxte schmieden, die deinen Schild ausschalten

## Apokalypse

- Deutlich mehr Zombies, zusätzliche Gruppen um dich herum (auch tagsüber – aber nicht im Fackellicht)
- Schlaue Zombies **verbrennen nicht in der Sonne** (einstellbar)
- **Hordennacht** alle 7 Tage: riesige Horden, die genau wissen, wo du bist
  (ändern mit `/apokalypse hordentimer <tage>`)

## Befehle

| Befehl | Wirkung |
|---|---|
| `/apokalypse` | Stufe, Fähigkeiten und was die Zombies über dich gelernt haben |
| `/apokalypse lernen` | Nur das Gelernte anzeigen |
| `/apokalypse timer [minuten\|an\|aus]` | Timer anzeigen oder einstellen: alle wie viele Minuten eine neue Stufe (Einstellen: OP) |
| `/apokalypse hordentimer [tage]` | Alle wie viele Tage eine Hordennacht kommt (Einstellen: OP) |
| `/apokalypse stufe <1-10>` | Intelligenz festsetzen (OP) – `stufe auto` = wieder mit der Zeit wachsen |
| `/apokalypse horde [anzahl]` | Horde auf dich hetzen (OP) |
| `/apokalypse zombie <rolle>` | Schlauen Zombie mit Rolle spawnen: miner, builder, hunter, demolisher, smith, guard (OP) |
| `/apokalypse hordennacht` | Hordennacht sofort starten (OP) |
| `/apokalypse debug true` | Über den Köpfen anzeigen, was die Zombies gerade vorhaben (OP) |
| `/apokalypse zuruecksetzen` | Stufe und Gelerntes zurücksetzen (OP) |

## Einstellungen

`config/zombieapokalypse-common.toml`: Startstufe, Timer (`minutesPerLevel`, `showTimer`), Lernen an/aus,
jede Fähigkeit einzeln (Klettern, Graben, TNT, Truhen plündern, Portale …), Geschwindigkeit, Abbautempo,
Sonnenbrand, Zombies pro Spieler, Hordennächte, Leistungsgrenzen.

Zombies bauen nur Blöcke ab, wenn die Spielregel `mobGriefing` an ist. Grundgestein, Truhen, Betten,
Spawner, Portale usw. fassen sie nie an (Tag `zombieapokalypse:zombie_proof`).

## Installation

Die fertige JAR (`zombieapokalypse-<version>-forge-1.20.1.jar`) findest du unter **[Releases](../../releases/latest)**.
In den `mods`-Ordner einer Minecraft-**1.20.1**-Installation mit **Forge 47.x** legen.

## Automatisch getestet

Bei jedem Build laufen 14 Tests in einer echten Minecraft-Welt. Die Tests sind streng: Der Zombie muss wirklich beim Ziel
ankommen (Sichtkontakt, keine Wand dazwischen) und es auf die erwartete Art geschafft haben. Nur wenn alle bestehen,
wird eine neue Version veröffentlicht. Der Timer muss alle 30 Minuten eine Stufe weiterschalten und richtig herunterzählen.
Ein Zombie muss jeweils …
- sich senkrecht zu einem Ziel in einer Höhle runtergraben
- sich zu einer entfernten Höhle durch den Stein graben
- eine Säule bauen, um auf einen Turm zu kommen
- ohne Blöcke die Turmwand hochklettern
- eine Brücke über einen Abgrund bauen
- sich durch eine Bunkerwand graben
- die Bunkerwand mit TNT sprengen
- sich selbst ein Eisenschwert herstellen (Bretter, Werkbank, Holzspitzhacke, Stein abbauen, Ofen, Eisen schmelzen)
- als Schmied seine Ersatzrüstung einem Kameraden bringen
- ein Netherportal aus Obsidian bauen und entzünden
- einem Ziel auf einer Säule den Block unter den Füßen wegschlagen
- ohne Spitzhacke eine Eisentür öffnen, indem er den Knopf daneben drückt

## Selbst bauen

Java 17 und Internet: `gradlew build` → `build/libs/zombieapokalypse-1.1.0-forge-1.20.1.jar`

Automatische Tests in einer echten Minecraft-Welt (Graben, Säule bauen, Klettern, Tunnel, Eisen-Ausrüstung):
`gradlew runGameTestServer`

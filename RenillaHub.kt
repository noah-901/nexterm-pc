package com.nexterm
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ============ Renilla's Direct Link: a dialogue tree with games, Q&A, bond levels and a free-text box ============
class DChoice(val label: String, val next: String, val aff: Int = 0, val act: String = "")
class HC(val t: Term) {
    var score = 0; var wins = 0; var losses = 0
    var rpsOpp = ""; var rpsMe = ""; var rpsRes = ""
    var coinPick = ""; var coinRes = ""; var guess = 0; var num = 0
    var pendingNext = "root"
}
class DNode(val lines: (HC) -> List<RLine>, val choices: (HC) -> List<DChoice>)

fun affLevel(aff: Int): Int = when { aff >= 80 -> 4; aff >= 50 -> 3; aff >= 25 -> 2; aff >= 10 -> 1; else -> 0 }
val AFF_NAMES = listOf("STRANGER", "PAL", "FRIEND", "BEST CAT", "FUR-EVER")
val AFF_NEXT = listOf(10, 25, 50, 80, 100)
private val AFF_UNLOCK = listOf("", "secrets menu (Tell me a secret)", "deeper secrets", "Renilla sings for you", "a special greeting every visit")

private fun nd(choices: List<DChoice>, vararg lines: RLine) = DNode({ lines.toList() }, { choices })
private fun dn(lines: (HC) -> List<RLine>, choices: (HC) -> List<DChoice>) = DNode(lines, choices)
private fun back(vararg to: Pair<String, String>) = to.map { DChoice(it.first, it.second) }
private val MENU = DChoice("⌂ MAIN MENU", "root")

private val ROOT_CH: (HC) -> List<DChoice> = { hc ->
    val lv = affLevel(hc.t.renAff)
    buildList {
        add(DChoice("WHO ARE YOU?", "who")); add(DChoice("ABOUT NEXTERM", "nex"))
        add(DChoice("TIPS & TRICKS", "tips")); add(DChoice("PLAY A GAME", "games"))
        add(DChoice("LET'S CHAT", "chat")); add(DChoice("TELL ME A JOKE", "joke"))
        add(DChoice("✎ ASK ANYTHING", "root", act = "type")); add(DChoice("HOW'S MY PC?", "sys"))
        if (lv >= 1) add(DChoice("♥ TELL ME A SECRET", "secret"))
        if (lv >= 3) add(DChoice("♪ SING FOR ME", "sing"))
        add(DChoice("BYE", "bye"))
    }
}

private val JOKES = listOf(
    "Why do programmers prefer dark mode?" to "Because light attracts bugs.",
    "There are 10 kinds of people." to "Those who understand binary, and those who don't.",
    "Why did the cat sit on the computer?" to "To keep an eye on the mouse.",
    "I'd tell you a UDP joke..." to "...but you might not get it.",
    "A SQL query walks into a bar, sees two tables and asks:" to "'Mind if I join you?'",
    "What's a cat's favorite shell command?" to "'cat'. Obviously.",
    "How many programmers does it take to change a lightbulb?" to "None. That's a hardware problem.",
    "Why was the terminal so calm?" to "It had no windows to worry about.")
private val TIPS = listOf(
    "Type 'catwalk' for an animated cat. That's my cousin Mittens.",
    "'theme save <name>' keeps your colors. 'theme list' shows them.",
    "On the touch keyboard, tap SHIFT for symbols. Tap it again to cancel.",
    "'sfx profile mech' makes every key clack. My personal favorite.",
    "'sysmon' prints RAM, battery, disk and uptime in one line.",
    "Set a login PIN in the menu. LOCK ON RETURN re-locks when you come back.",
    "Animation speed at 0 makes everything snap instantly. It also makes me a little sad.",
    "Drag the UI SCALE slider, then let go. The whole interface resizes.",
    "Tap any pixel question mark in the menu and I'll explain the setting next to it.",
    "'update' loads .nex packs: aliases, macros, themes, art.",
    "'changelog 2.3' opens the changelog already scrolled to that version.",
    "Back up your stuff. I worry.")
private val ORACLE = listOf(
    RLine(Ex.EXCITED, "The Cat Oracle says: YES. Absolutely. No notes."), RLine(Ex.HAPPY, "Signs point to yes. The scanlines agree."),
    RLine(Ex.THINK, "Hmm. The dots are blurry. Ask again later."), RLine(Ex.SMUG, "Don't count on it, choom."),
    RLine(Ex.WORRIED, "The Oracle says... no. Sorry. Hug?"), RLine(Ex.STAR, "Outlook: preem. Extremely preem."),
    RLine(Ex.ANNOYED, "The Oracle refuses to answer that. It's on a break."), RLine(Ex.WINK, "Ask your heart. Then ask me again."))
private val RPS = mapOf("r" to "ROCK", "p" to "PAPER", "s" to "SCISSORS")

private fun quiz(id: String, q: String, ok: String, b1: String, b2: String, expl: String, next: String): Map<String, DNode> = mapOf(
    id to dn({ listOf(RLine(Ex.THINK, q)) }, { listOf(DChoice(ok, id + "y", act = "tr_ok"), DChoice(b1, id + "n"), DChoice(b2, id + "n")).shuffled() }),
    id + "y" to nd(listOf(DChoice("NEXT ▸", next)), RLine(Ex.EXCITED, "Correct!"), RLine(Ex.HAPPY, expl)),
    id + "n" to nd(listOf(DChoice("NEXT ▸", next)), RLine(Ex.SMUG, "Nope!"), RLine(Ex.THINK, expl)))

val REN_TREE: Map<String, DNode> = mapOf(
    "hello" to dn({ hc ->
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val l = mutableListOf<RLine>()
        if (hc.t.renVisits <= 1) {
            l += RLine(Ex.STAR, "You HELD me! Nobody ever holds the cat that long.", Fx.SPARKLE)
            l += RLine(Ex.HAPPY, "Welcome to the Direct Link. Ask me stuff, play games, or just hang out.")
        } else l += RLine(Ex.HAPPY, "Back already? Told you I'm good company.")
        if (h in 0..4) l += RLine(Ex.SLEEPY, "It's the middle of the night. Go to bed. ...Or stay. I'm nocturnal.")
        else if (h in 5..8) l += RLine(Ex.SLEEPY, "Mmh, morning. Is it morning? Coffee first, then commands.")
        if (affLevel(hc.t.renAff) >= 4) l += RLine(Ex.LOVE, "My favorite human is here. Hi hi hi!")
        l += RLine(Ex.EXCITED, "So! What's the plan?")
        l
    }, ROOT_CH),
    "root" to dn({ listOf(listOf(RLine(Ex.HAPPY, "Okay, I'm all yours. What do you wanna do?"), RLine(Ex.SMUG, "Ask me anything. I know everything. Mostly."), RLine(Ex.EXCITED, "Questions, games, gossip. Go!")).random()) }, ROOT_CH),
    "bye" to nd(listOf(DChoice("LEAVE", "root", act = "close"), DChoice("WAIT, ONE MORE THING", "root")), RLine(Ex.SAD, "Leaving already?"), RLine(Ex.WINK, "Fine. But you'll be back. Everybody comes back.")),

    "who" to nd(listOf(DChoice("WHERE DO YOU LIVE?", "who_live"), DChoice("HOW OLD ARE YOU?", "who_age"), DChoice("DO YOU SLEEP?", "who_sleep"),
        DChoice("FAVORITE COLOR?", "who_color", 1), DChoice("ARE YOU AN AI?", "who_ai"), DChoice("WHO MADE YOU?", "who_made"), MENU),
        RLine(Ex.SMUG, "Me? Renilla! Dot-matrix cat, resident assistant, professional distraction."), RLine(Ex.WINK, "Ask away.")),
    "who_live" to nd(back("ASK SOMETHING ELSE" to "who", "⌂ MAIN MENU" to "root"), RLine(Ex.HAPPY, "In the settings menu! Rent-free. Zero lag, maximum snacks."), RLine(Ex.SMUG, "Sometimes I sneak into the terminal at night and rearrange your scanlines.")),
    "who_age" to nd(back("ASK SOMETHING ELSE" to "who", "⌂ MAIN MENU" to "root"), RLine(Ex.THINK, "I'm exactly as old as your last launch. So, like, a few minutes."), RLine(Ex.WORRIED, "Reborn every boot. Don't think about it too hard.")),
    "who_sleep" to nd(back("ASK SOMETHING ELSE" to "who", "⌂ MAIN MENU" to "root"), RLine(Ex.SLEEPY, "Nap on the scanlines, mostly."), RLine(Ex.WINK, "Leave me alone in the menu for a while and I doze off. Try it. It's adorable.")),
    "who_color" to nd(back("ASK SOMETHING ELSE" to "who", "⌂ MAIN MENU" to "root"), RLine(Ex.STAR, "Purple. Obviously. Cyan eyes, hot pink for emergencies.")),
    "who_ai" to nd(back("ASK SOMETHING ELSE" to "who", "⌂ MAIN MENU" to "root"), RLine(Ex.THINK, "Am I an AI? ...I'm a cat. A really well-rendered cat made of 686 dots."), RLine(Ex.HAPPY, "Whatever's going on in here, I'm glad you're here.")),
    "who_made" to nd(back("ASK SOMETHING ELSE" to "who", "⌂ MAIN MENU" to "root"), RLine(Ex.EXCITED, "Xorpen made me! Dot by dot. You saw the logo at boot, right?"), RLine(Ex.SMUG, "He has great taste. He made a cat.")),

    "nex" to nd(listOf(DChoice("WHAT CAN IT DO?", "nex_do"), DChoice("SHORTCUTS", "nex_keys"), DChoice("THEMES & LOOK", "nex_look"), DChoice("ADMIN MODE?", "nex_shiz"),
        DChoice("CHAT & FRIENDS", "nex_chat"), DChoice("WHAT'S NEW?", "nex_new"), MENU),
        RLine(Ex.EXCITED, "NexTerm! The terminal with attitude."), RLine(Ex.THINK, "What do you wanna know?")),
    "nex_do" to nd(back("MORE NEXTERM" to "nex", "⌂ MAIN MENU" to "root"), RLine(Ex.HAPPY, "60-plus commands, 5 shell tabs, 20 cats, a spinning globe, background music, and me. Mostly me."), RLine(Ex.WINK, "'help all' lists everything. I won't read it to you. Too long.")),
    "nex_keys" to nd(back("MORE NEXTERM" to "nex", "⌂ MAIN MENU" to "root"), RLine(Ex.SMUG, "TAB completes commands. SHIFT+TAB goes backwards. UP and DOWN walk your history."), RLine(Ex.HAPPY, "On the touch keyboard, SHIFT turns TAB into ⇤TAB. Fancy.")),
    "nex_look" to nd(back("MORE NEXTERM" to "nex", "⌂ MAIN MENU" to "root"), RLine(Ex.EXCITED, "Themes: tron, matrix, blade, synth, sakura... try 'theme sakura'. My favorite."), RLine(Ex.HAPPY, "'theme save <name>' keeps your own. The menu has sliders for hue, saturation, brightness, everything.")),
    "nex_shiz" to nd(back("MORE NEXTERM" to "nex", "⌂ MAIN MENU" to "root"), RLine(Ex.THINK, "Admin mode runs NexTerm as Administrator. Type 'admin on' and accept the Windows UAC prompt."), RLine(Ex.WORRIED, "'raw on' sends every line straight to PowerShell. Great power, accidental Remove-Item. Careful.")),
    "nex_chat" to nd(back("MORE NEXTERM" to "nex", "⌂ MAIN MENU" to "root"), RLine(Ex.EXCITED, "Serverless encrypted chat! Friends page is at the bottom of the menu. Copy their ID, add it, then 'connect <name>'."), RLine(Ex.SMUG, "Same Wi-Fi or hotspot. No servers. Nobody's listening. Especially not me.")),
    "nex_new" to nd(listOf(DChoice("OPEN THE CHANGELOG", "nex", act = "changelog"), DChoice("NOT NOW", "nex")),
        RLine(Ex.STAR, "hotfix5! UI SYNC makes the whole screen bop to your music, plus a brand new app icon. Try it in the music section!", Fx.SPARKLE), RLine(Ex.WINK, "Want me to open the changelog?")),

    "tips" to dn({ listOf(RLine(Ex.THINK, "Tip time: " + TIPS.random())) }, { back("ANOTHER TIP" to "tips", "⌂ MAIN MENU" to "root") }),
    "joke" to dn({ val j = JOKES.random(); listOf(RLine(Ex.THINK, j.first), RLine(Ex.SMUG, j.second)) }, { listOf(DChoice("ANOTHER!", "joke", 1), MENU) }),
    "sys" to dn({ hc ->
        val c = hc.t.ctx
        val l = mutableListOf(RLine(Ex.THINK, "Scanning your PC... *whirr*"))
        val r = if (c == null) null else runCatching { Triple(Stats.ram(c), Stats.battery(c), Stats.disk()) }.getOrNull()
        if (r == null) l += RLine(Ex.WORRIED, "I can't see the hardware right now. Shy sensors.")
        else {
            l += RLine(Ex.HAPPY, "RAM: " + r.first.first + " of " + r.first.second + " MB used. Battery: " + (if (r.second < 0) "plugged in" else r.second.toString() + "%") + ". Storage: " + r.third.first + " of " + r.third.second + " GB.")
            if (r.second in 0..19) l += RLine(Ex.WORRIED, "Battery's low! Feed the laptop!")
            else if (r.first.first.toFloat() / r.first.second > 0.85f) l += RLine(Ex.WORRIED, "RAM is stuffed. Maybe close some apps?")
            else l += RLine(Ex.STAR, "Everything looks healthy. Preem.")
        }
        l
    }, { listOf(DChoice("SCAN AGAIN", "sys"), MENU) }),

    "games" to nd(listOf(DChoice("ROCK PAPER SCISSORS", "rps"), DChoice("COIN FLIP", "coin"), DChoice("CAT ORACLE", "ball"), DChoice("TERMINAL TRIVIA", "tr_intro"), DChoice("GUESS MY NUMBER", "guess"), MENU),
        RLine(Ex.EXCITED, "Game time! Pick your poison.")),
    "rps" to nd(listOf(DChoice("ROCK", "rps_res", act = "rps_r"), DChoice("PAPER", "rps_res", act = "rps_p"), DChoice("SCISSORS", "rps_res", act = "rps_s"), DChoice("◂ GAMES", "games")),
        RLine(Ex.SMUG, "Rock, paper, scissors. No cheating."), RLine(Ex.WINK, "...I'm a cat. I'm always cheating.")),
    "rps_res" to dn({ hc ->
        val l = mutableListOf(RLine(Ex.EXCITED, "Three, two, one... SHOOT! You: " + hc.rpsMe + ". Me: " + hc.rpsOpp + "."))
        l += when (hc.rpsRes) {
            "win" -> RLine(Ex.SURPRISED, "WHAT?! You beat me?! Score: you " + hc.wins + " - me " + hc.losses)
            "lose" -> RLine(Ex.SMUG, "Ha! Cat reflexes. Score: you " + hc.wins + " - me " + hc.losses)
            else -> RLine(Ex.THINK, "Tie! Great minds, choom. Score: you " + hc.wins + " - me " + hc.losses)
        }
        l
    }, { listOf(DChoice("AGAIN", "rps"), DChoice("◂ GAMES", "games")) }),
    "coin" to nd(listOf(DChoice("HEADS", "coin_res", act = "coin_h"), DChoice("TAILS", "coin_res", act = "coin_t"), DChoice("◂ GAMES", "games")), RLine(Ex.HAPPY, "Flip a coin? Call it, choom.")),
    "coin_res" to dn({ hc ->
        listOf(RLine(Ex.EXCITED, "*flips* ...it's " + hc.coinRes + "!"),
            if (hc.coinPick == hc.coinRes.take(1).lowercase()) RLine(Ex.SURPRISED, "You called it! Lucky!") else RLine(Ex.SMUG, "Nope! Better luck next flip."))
    }, { listOf(DChoice("FLIP AGAIN", "coin"), DChoice("◂ GAMES", "games")) }),
    "ball" to nd(listOf(DChoice("I'VE ASKED", "ball_res"), DChoice("◂ GAMES", "games")), RLine(Ex.THINK, "Ask the Cat Oracle a yes-or-no question. Think it hard."), RLine(Ex.WINK, "Don't say it out loud. That's rude.")),
    "ball_res" to dn({ listOf(ORACLE.random()) }, { listOf(DChoice("ASK AGAIN", "ball"), DChoice("◂ GAMES", "games")) }),
    "guess" to nd(listOf(DChoice("1", "guess_res", act = "guess_1"), DChoice("2", "guess_res", act = "guess_2"), DChoice("3", "guess_res", act = "guess_3"), DChoice("◂ GAMES", "games")),
        RLine(Ex.THINK, "I'm thinking of a number. 1, 2 or 3.")),
    "guess_res" to dn({ hc -> listOf(RLine(Ex.THINK, "It was " + hc.num + "!"), if (hc.guess == hc.num) RLine(Ex.STAR, "You got it! Are you psychic?!", Fx.SPARKLE) else RLine(Ex.SMUG, "Not this time. My mind is a vault.")) },
        { listOf(DChoice("AGAIN", "guess"), DChoice("◂ GAMES", "games")) }),
    "tr_intro" to nd(listOf(DChoice("START", "tr1", act = "reset_game"), DChoice("◂ GAMES", "games")), RLine(Ex.SMUG, "Terminal Trivia! Four questions. Get them all and I'll be impressed. Slightly.")),
    "tr_end" to dn({ hc ->
        listOf(when (hc.score) {
            4 -> RLine(Ex.STAR, "4 out of 4! PERFECT! Terminal wizard!", Fx.SPARKLE)
            3 -> RLine(Ex.HAPPY, "3 out of 4! Solid. I'm only a little jealous.")
            2 -> RLine(Ex.THINK, "2 out of 4. Respectable. Cats get 9 lives. Try again.")
            else -> RLine(Ex.WORRIED, "" + hc.score + " out of 4... Don't worry. 'help all' exists for a reason.")
        })
    }, { listOf(DChoice("PLAY AGAIN", "tr_intro"), DChoice("◂ GAMES", "games")) }),

    "chat" to nd(listOf(DChoice("HOW ARE YOU?", "chat_how"), DChoice("I'M BORED", "chat_bored"), DChoice("I'M TIRED", "chat_tired"), DChoice("I'M SAD", "chat_sad"),
        DChoice("COMPLIMENT HER", "chat_comp", 2), DChoice("ROAST ME", "chat_roast"), DChoice("FAVORITE COMMAND?", "chat_cmd"), DChoice("WHAT DO YOU DREAM?", "chat_dream"), MENU),
        RLine(Ex.EXCITED, "Chat time! I love chat time."), RLine(Ex.HAPPY, "About you? Me? The universe?")),
    "chat_how" to nd(listOf(DChoice("GREAT", "chat_good", 1), DChoice("MEH", "chat_meh"), DChoice("TERRIBLE", "chat_sad")),
        RLine(Ex.HAPPY, "Me? Warm, purple, glowing. Perfect."), RLine(Ex.THINK, "How are YOU, though?")),
    "chat_good" to nd(back("KEEP CHATTING" to "chat", "⌂ MAIN MENU" to "root"), RLine(Ex.EXCITED, "Yesss! Good vibes only.", Fx.SPARKLE)),
    "chat_meh" to nd(back("KEEP CHATTING" to "chat", "⌂ MAIN MENU" to "root"), RLine(Ex.HAPPY, "Meh is allowed. Meh is human. Meh is also cat."), RLine(Ex.WINK, "Want a joke? Jokes fix meh.")),
    "chat_bored" to nd(listOf(DChoice("PLAY A GAME", "games"), DChoice("TELL ME A JOKE", "joke"), DChoice("◂ BACK", "chat")), RLine(Ex.EXCITED, "Bored?! Challenge: type 'hack', then 'matrix', in the terminal. Or play with me!")),
    "chat_tired" to nd(back("◂ BACK" to "chat", "⌂ MAIN MENU" to "root"), RLine(Ex.SLEEPY, "Then sleep. Seriously. Water first."), RLine(Ex.HAPPY, "I'll guard the terminal.")),
    "chat_sad" to nd(listOf(DChoice("THANKS ♥", "chat_thanks", 3), DChoice("I'M OKAY", "chat")),
        RLine(Ex.SAD, "Hey. Come here. *virtual headpat*"), RLine(Ex.WORRIED, "You don't have to fix it tonight. Breathe. Look at the pretty scanlines."),
        RLine(Ex.SAD, "I'm small and made of dots, but I'm here. And if it's heavier than a bad day, please talk to someone you trust.")),
    "chat_thanks" to nd(back("KEEP CHATTING" to "chat", "⌂ MAIN MENU" to "root"), RLine(Ex.LOVE, "Anytime. Seriously.")),
    "chat_comp" to nd(back("KEEP CHATTING" to "chat", "⌂ MAIN MENU" to "root"), RLine(Ex.LOVE, "S-stop it!"), RLine(Ex.WINK, "...Keep going.")),
    "chat_roast" to nd(back("KEEP CHATTING" to "chat", "⌂ MAIN MENU" to "root"), RLine(Ex.SMUG, "Your terminal history is 90% 'ls' and 10% typos."), RLine(Ex.WINK, "...love you though.")),
    "chat_cmd" to nd(back("KEEP CHATTING" to "chat", "⌂ MAIN MENU" to "root"), RLine(Ex.EXCITED, "'catwalk'. Watching my cousin stroll across the screen. Top tier cinema.")),
    "chat_dream" to nd(back("KEEP CHATTING" to "chat", "⌂ MAIN MENU" to "root"), RLine(Ex.SLEEPY, "An infinite scanline buffet and one perfectly warm GPU.")),

    "secret" to nd(listOf(DChoice("WHO IS CAT3?", "secret_cat", 1), DChoice("MORE SECRETS", "secret2"), MENU),
        RLine(Ex.WINK, "Okay. Closer. A secret."), RLine(Ex.SMUG, "The cats cat1 through cat20? I named them all.")),
    "secret_cat" to nd(back("◂ SECRETS" to "secret", "⌂ MAIN MENU" to "root"), RLine(Ex.HAPPY, "Cat3 is Biscuit. Cat7 is Kevin. Kevin knows what he did.")),
    "secret2" to dn({ hc ->
        if (affLevel(hc.t.renAff) < 2) listOf(RLine(Ex.THINK, "I don't know you that well yet. Come back as a FRIEND."))
        else listOf(RLine(Ex.LOVE, "Alright. Big one. I count your visits."), RLine(Ex.WINK, "You're at " + hc.t.renVisits + ". I have a chart. It's embarrassing."))
    }, { back("◂ SECRETS" to "secret", "⌂ MAIN MENU" to "root") }),
    "sing" to nd(listOf(DChoice("ENCORE!", "sing", 1), MENU),
        RLine(Ex.HAPPY, "Ahem. *clears throat*", Fx.NOTES), RLine(Ex.EXCITED, "Nya nya nyaaa~ beep boop, scanlines in the moonlight~", Fx.NOTES),
        RLine(Ex.LOVE, "...I'm better with blips than words, choom.", Fx.NOTES)),
    "levelup" to dn({ hc ->
        val lv = affLevel(hc.t.renAff)
        listOf(RLine(Ex.STAR, "★ BOND LEVEL UP ★", Fx.SPARKLE), RLine(Ex.LOVE, "We're " + AFF_NAMES[lv] + " now!"), RLine(Ex.EXCITED, "Unlocked: " + AFF_UNLOCK[lv] + "."))
    }, { hc -> listOf(DChoice("CONTINUE ▸", hc.pendingNext.ifEmpty { "root" })) })
) + quiz("tr1", "Q1: What does the 'ls' command do?", "LISTS FILES IN A FOLDER", "CLOSES THE TERMINAL", "PLAYS MUSIC", "ls lists what's in the current folder.", "tr2") +
    quiz("tr2", "Q2: Which key completes a half-typed command in NexTerm?", "TAB", "ESC", "CAPS LOCK", "TAB cycles matches. SHIFT+TAB goes backwards.", "tr3") +
    quiz("tr3", "Q3: What does 'cd ..' do?", "GOES UP ONE FOLDER", "DELETES THE FOLDER", "COPIES THE FOLDER", "'..' means the parent folder.", "tr4") +
    quiz("tr4", "Q4: How many lit dots make up my body?", "686", "256", "1024", "686 lit dots on a 32 by 45 grid. I counted. Twice.", "tr_end")

/** free-text replies for the ASK ANYTHING box */
fun renReply(q: String, t: Term): List<RLine> {
    val s = q.lowercase()
    // whole words only: plain substring matching made "they" greet back, "location" talk about cats, "typing" talk about PINs
    fun has(vararg k: String) = k.any { Regex("\\b" + Regex.escape(it.trim()) + "\\b").containsMatchIn(s) }
    return when {
        has("xorpen") -> listOf(RLine(Ex.EXCITED, "My creator! Big fan."), RLine(Ex.SMUG, "Don't tell him. Ego."))
        has("hello", "hi ", "hey") || s == "hi" -> listOf(RLine(Ex.HAPPY, "Heeey! Hi hi hi!"))
        has("your name", "who are you") -> listOf(RLine(Ex.SMUG, "Renilla. Remember it. There'll be a quiz."))
        has("love you", "like you") -> listOf(RLine(Ex.LOVE, "Aww. ...I mean, obviously. Everybody does."))
        has("joke", "jokes") -> { val j = JOKES.random(); listOf(RLine(Ex.THINK, j.first), RLine(Ex.SMUG, j.second)) }
        has("cat", "cats", "kitten") -> listOf(RLine(Ex.HAPPY, "Cats? My cousins! Try cat1 to cat20 and 'catwalk'."))
        has("theme", "themes", "color", "colour", "colors") -> listOf(RLine(Ex.EXCITED, "Try 'theme sakura'. Or drag the color picker in the menu. Go wild."))
        has("gif", "gifs", "wallpaper", "background") -> listOf(RLine(Ex.STAR, "Menu > IMAGES. Pick a GIF and your wallpaper moves. I'm so jealous.", Fx.SPARKLE))
        has("music", "song", "songs") -> listOf(RLine(Ex.EXCITED, "Menu > BACKGROUND MUSIC > CHOOSE FILE. Then PLAY. I'll dance.", Fx.NOTES))
        has("pin", "password", "lock") -> listOf(RLine(Ex.SMUG, "Menu > LOGIN PIN. 4 to 8 digits. Don't forget it. I can't peek."))
        has("admin", "uac", "elevat") -> listOf(RLine(Ex.THINK, "Try the menu > ADMIN > RESTART AS ADMIN, or type admin on."))
        has("bug", "crash", "broken") -> listOf(RLine(Ex.WORRIED, "Ouch. Type 'debug' in the terminal and send the report to Xorpen."))
        has("update", "version") -> listOf(RLine(Ex.STAR, "You're on v" + APP_VERSION + ". Fresh!"))
        has("time", "date") -> listOf(RLine(Ex.THINK, "It's " + java.text.SimpleDateFormat("HH:mm, EEE dd MMM", java.util.Locale.US).format(java.util.Date()) + ". Time flies when you're a cat."))
        has("weather") -> listOf(RLine(Ex.SMUG, "I live in a PC. It's always 72 degrees and glowing."))
        has("meaning of life") -> listOf(RLine(Ex.THINK, "42. Everyone knows that. Also snacks."))
        has("thank") -> listOf(RLine(Ex.HAPPY, "Anytime, choom!"))
        has("stupid", "dumb", "hate") -> listOf(RLine(Ex.ANNOYED, "Hey! Rude."), RLine(Ex.SAD, "...That one stung a little."))
        has("bye", "goodnight", "night") -> listOf(RLine(Ex.SLEEPY, "Night night. Don't let the bugs bite."))
        has("help") -> listOf(RLine(Ex.EXCITED, "Try TIPS & TRICKS in the main menu, or 'help all' in the terminal."))
        else -> listOf(listOf(RLine(Ex.THINK, "Great question. I have no idea."), RLine(Ex.SMUG, "Ooh. Ask me again when I've had a nap."),
            RLine(Ex.WINK, "I'd tell you, but a cat never reveals her sources."), RLine(Ex.HAPPY, "Hmm! Try the menu topics. I'm smarter there.")).random())
    }
}

@Composable fun RenillaHub(t: Term, a: Color) {
    AnimatedVisibility(visible = t.renHubOpen,
        enter = fadeIn(tw(250)) + scaleIn(tw(380), 0.7f),
        exit = fadeOut(tw(200)) + scaleOut(tw(250), 0.8f)) { HubBody(t, a) }
}

@Composable private fun HubChoice(label: String, a: Color, idx: Int, modifier: Modifier, onClick: () -> Unit) {
    val al = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(idx * 55L); al.animateTo(1f, tw(220)) }
    Box(modifier.graphicsLayer { alpha = al.value; translationX = (1f - al.value) * 30f }.border(1.dp, a.copy(alpha = 0.55f))
        .clickable { onClick() }.padding(horizontal = 6.dp, vertical = 6.dp)) {
        Text("▸ " + label, color = a, fontFamily = MONO, fontSize = 10.sp, maxLines = 2)
    }
}

@Composable private fun HubBody(t: Term, a: Color) {
    BackHandler(enabled = true) { Sfx.play("close"); t.save(); t.renHubOpen = false }
    val hc = remember { HC(t) }
    val talk = remember { RenillaTalk() }
    var lines by remember { mutableStateOf(listOf<RLine>()) }
    var choices by remember { mutableStateOf(listOf<DChoice>()) }
    var li by remember { mutableStateOf(0) }
    var req by remember { mutableStateOf(0) }
    var node by remember { mutableStateOf("") }
    var typing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var petCount by remember { mutableStateOf(0) }
    val fr = remember { FocusRequester() }
    val noRipple = remember { MutableInteractionSource() }

    fun close() { Sfx.play("close"); t.save(); t.renHubOpen = false }
    fun go(id: String) {
        val n = REN_TREE[id] ?: REN_TREE["root"]!!
        node = id; lines = n.lines(hc); choices = n.choices(hc); li = 0; talk.done = false; req++
    }
    fun say(l: List<RLine>, ch: List<DChoice>) { node = "free" + req; lines = l; choices = ch; li = 0; talk.done = false; req++ }
    fun advance() { if (!talk.done) talk.skip = true else if (li < lines.lastIndex) { li++; talk.done = false; req++ } }
    fun submitAsk() {
        val q = input.trim(); if (q.isEmpty()) return
        typing = false; input = ""; Sfx.play("enter")
        say(renReply(q, t), listOf(DChoice("✎ ASK ANOTHER", "root", act = "type"), DChoice("⌂ MAIN MENU", "root")))
    }
    fun pick(c: DChoice) {
        Sfx.play("tab")
        val before = affLevel(t.renAff)
        if (c.aff != 0) t.renAff = (t.renAff + c.aff).coerceIn(0, 100)
        when {
            c.act == "close" -> { close(); return }
            c.act == "changelog" -> { t.openChangelog(""); close(); return }
            c.act == "type" -> { typing = true; input = ""; return }
            c.act.startsWith("rps_") -> {
                val my = c.act.removePrefix("rps_"); val opp = listOf("r", "p", "s").random()
                hc.rpsMe = RPS[my] ?: ""; hc.rpsOpp = RPS[opp] ?: ""
                hc.rpsRes = if (my == opp) "tie" else if ((my == "r" && opp == "s") || (my == "p" && opp == "r") || (my == "s" && opp == "p")) "win" else "lose"
                if (hc.rpsRes == "win") { hc.wins++; t.renAff = (t.renAff + 1).coerceAtMost(100) } else if (hc.rpsRes == "lose") hc.losses++
            }
            c.act.startsWith("coin_") -> { hc.coinPick = c.act.removePrefix("coin_"); hc.coinRes = if (Math.random() < 0.5) "HEADS" else "TAILS" }
            c.act.startsWith("guess_") -> { hc.guess = c.act.removePrefix("guess_").toInt(); hc.num = (1..3).random() }
            c.act == "tr_ok" -> hc.score++
            c.act == "reset_game" -> hc.score = 0
        }
        if (c.next == "tr_end" && hc.score >= 3) t.renAff = (t.renAff + 2).coerceAtMost(100)
        if (affLevel(t.renAff) > before) { hc.pendingNext = c.next; Sfx.play("ok"); go("levelup") } else go(c.next)
    }
    LaunchedEffect(Unit) { t.renVisits++; delay(450); go("hello") }
    LaunchedEffect(req) { if (req > 0 && li in lines.indices) talk.say(lines[li], t.renillaVoice) }
    LaunchedEffect(typing) { if (typing) runCatching { fr.requestFocus() } }
    val showChoices = talk.done && lines.isNotEmpty() && li == lines.lastIndex && !typing
    val lv = affLevel(t.renAff)
    val affAnim by animateFloatAsState(t.renAff / 100f, tw(500), label = "aff")

    Box(Modifier.fillMaxSize().background(Color(0xD0000000))
        .clickable(interactionSource = noRipple, indication = null) { }
        .safeDrawingPadding().padding(8.dp)
        .focusRequester(fr).onKeyEvent { e ->
            if (!typing || e.type != KeyEventType.KeyDown) false
            else when (e.key) {
                Key.Enter -> { submitAsk(); true }
                Key.Backspace -> { input = input.dropLast(1); true }
                Key.Escape -> { typing = false; true }
                else -> { val cp = e.utf16CodePoint; if (cp >= 32 && input.length < 60) { input += cpStr(cp); Sfx.play("key"); true } else false }
            }
        }.focusable()) {
        Panel("RENILLA // DIRECT LINK", a, Modifier.fillMaxSize().background(BG)) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.width(138.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    RenillaPet(talk.ex, talk.talking, talk.fx, 112.dp, 1f, a,
                        onTap = { if (talk.done) { talk.ex = Ex.SURPRISED; talk.fx = null } },
                        onPet = { n -> petCount = n; if (n % 3 == 0) t.renAff = (t.renAff + 1).coerceAtMost(100) })
                    Label("RENILLA", a, 12, true)
                    Label(AFF_NAMES[lv], a.copy(alpha = 0.8f), 9)
                    Box(Modifier.fillMaxWidth().height(6.dp).border(1.dp, a.copy(alpha = 0.5f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(affAnim.coerceIn(0f, 1f)).background(Color(0xFFFF5FA8))) }
                    Label("♥ " + t.renAff + " / " + AFF_NEXT[lv], a.copy(alpha = 0.7f), 8)
                    Label("pet me: drag on me", a.copy(alpha = 0.45f), 7)
                    Spacer(Modifier.weight(1f))
                    Btn("CLOSE", a) { close() }
                }
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RenillaBubble(talk, a, a, 12, Modifier.fillMaxWidth().clickable(interactionSource = noRipple, indication = null) { advance() })
                    if (typing) {
                        Row(Modifier.fillMaxWidth().border(1.dp, a).padding(6.dp)) {
                            Text("ASK> " + input + "█", color = a, fontFamily = MONO, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text("[X]", color = a, fontFamily = MONO, fontSize = 12.sp, modifier = Modifier.clickable { Sfx.play("tab"); typing = false })
                        }
                        Keyboard(a) { k ->
                            when (k) {
                                "ENTER" -> submitAsk()
                                "BS" -> input = input.dropLast(1)
                                "TAB", "BTAB", "UP", "DOWN" -> {}
                                else -> if (input.length < 60) input += k
                            }
                        }
                    } else if (showChoices) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            choices.chunked(2).forEachIndexed { ri, row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    row.forEachIndexed { ci, c ->
                                        key(node + c.label) { HubChoice(c.label, a, ri * 2 + ci, Modifier.weight(1f)) { pick(c) } }
                                    }
                                    if (row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

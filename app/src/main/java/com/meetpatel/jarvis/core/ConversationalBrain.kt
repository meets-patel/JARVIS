package com.meetpatel.jarvis.core

import java.util.Calendar
import kotlin.random.Random

/**
 * Warm, witty, human-like offline conversational layer (English + Hinglish + Hindi + Gujarati).
 * Gives natural, varied responses immediately even before Gemma 3 1B is loaded,
 * and handles common human banter, follow-ups, greetings, jokes, motivation, and emotional cues.
 */
object ConversationalBrain {

    private val random = Random(System.currentTimeMillis())

    data class Reply(val text: String, val endConversation: Boolean = false)

    fun replyIfConversational(rawInput: String, userName: String? = null): Reply? {
        val text = rawInput.trim()
        val lower = text.lowercase()
            .replace(Regex("""[?!.,।]+$"""), "")
            .trim()
        if (lower.isEmpty()) return null

        val nameSuffix = if (!userName.isNullOrBlank()) ", $userName" else ""

        // Farewell / end hands-free dialogue
        if (matchesExactOrContains(
                lower,
                "bye", "goodbye", "good night", "goodnight", "shubh ratri", "so jao", "chalta hoon",
                "bas itna hi", "that's all", "nothing else", "stop listening", "sleep mode", "go to sleep",
                "bas jarvis", "ok bye", "see you", "aavjo"
            )
        ) {
            val isNight = lower.contains("night") || lower.contains("ratri") || lower.contains("so jao")
            val msg = if (isNight) {
                pick(
                    "Good night$nameSuffix! Aaram se so jao, main background mein ready hoon.",
                    "Shubh ratri$nameSuffix. Jab bhi zaroorat ho bas Hey Jarvis bol dena."
                )
            } else {
                pick(
                    "Okay$nameSuffix, standing by! Jab zaroorat ho bas bula lena.",
                    "Theek hai$nameSuffix, main yahin hoon. Hey Jarvis bolke wapas baat kar lena!"
                )
            }
            return Reply(msg, endConversation = true)
        }

        // Gratitude
        if (matchesExactOrContains(
                lower,
                "thank you", "thanks", "shukriya", "dhanyawad", "aabhar", "thx", "awesome", "nice job",
                "great job", "mast kaam", "badhiya", "shabash"
            )
        ) {
            return Reply(
                pick(
                    "Anytime$nameSuffix! Aur kuch karna ho to batao.",
                    "Hamesha aapke liye ready hoon$nameSuffix. Batao next kya karein?",
                    "My pleasure$nameSuffix! Bas bolte jao, karta jaunga.",
                    "Bilkul$nameSuffix, kaam hona chahiye! Aur koi hukm?"
                )
            )
        }

        // Greetings (time-aware!)
        if (lower in setOf(
                "hi", "hello", "hey", "namaste", "namaskar", "kem cho", "kaise ho", "kya haal",
                "hii", "helo", "yo", "sup", "good evening", "good afternoon"
            ) || lower.startsWith("hi ") || lower.startsWith("hello ") || lower.contains("kaise ho") ||
            lower.contains("kem cho") || lower.contains("kya haal") || lower.contains("how are you")
        ) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val greet = when {
                hour < 12 -> "Good morning"
                hour < 17 -> "Good afternoon"
                hour < 21 -> "Good evening"
                else -> "Hey"
            }
            if (lower.contains("kem cho")) {
                return Reply("Ekdam majama$nameSuffix! Tame kaho, kem cho? Shu kaam karvu che aaje?")
            }
            if (lower.contains("kaise ho") || lower.contains("kya haal") || lower.contains("how are you")) {
                return Reply(
                    pick(
                        "Main ekdam mast hoon$nameSuffix! Phone bhi full fit chal raha hai. Tum batao, kya plan hai?",
                        "Sab badhiya hai$nameSuffix, ready to roll! Aapka din kaisa ja raha hai?",
                        "Feeling sharp and 100% offline$nameSuffix! Batao kya madad karun?"
                    )
                )
            }
            return Reply(
                pick(
                    "$greet$nameSuffix! Haan bolo, main sun raha hoon.",
                    "$greet$nameSuffix! Kya haal hain? Aaj kya kaam karein?",
                    "Hey$nameSuffix! Batao, kya karun aapke liye?"
                )
            )
        }

        // What are you doing
        if (matchesExactOrContains(lower, "kya kar rahe", "what are you doing", "what's up", "shu kare che")) {
            return Reply(
                pick(
                    "Bas aapka intezaar kar raha tha$nameSuffix! Batao koi kaam hai ya bas gappe maarni hain?",
                    "Offline baithe dimag tez rakh raha tha$nameSuffix. Kya karna hai batao!"
                )
            )
        }

        // Identity / Creator
        if (matchesExactOrContains(lower, "who are you", "tum kaun ho", "tera naam", "what is your name", "who made you", "kisne banaya")) {
            return Reply(
                pick(
                    "Main JARVIS hoon$nameSuffix — Meet Patel ka banaya hua aapka personal 100% offline AI dost aur assistant.",
                    "Naam hai JARVIS, creator hain Meet Patel! Main bina internet aapke phone mein hi rehkar kaam karta hoon."
                )
            )
        }

        // Bored / tired / stressed / sad
        if (matchesExactOrContains(lower, "bored", "bore ho raha", "bor", "thak gaya", "tired", "stressed", "sad", "dukhi", "mood off")) {
            return Reply(
                pick(
                    "Arey$nameSuffix, thoda break le lo! Chaho to ek mast joke sunaun ya gaana chalu kar du?",
                    "Hota hai kabhi kabhi$nameSuffix. Ek glass paani piyo, 2 minute deep breath lo — main hoon na saath!",
                    "Thoda relax karo$nameSuffix! Bolo ek badhiya motivation line sunaun ya music play karun?"
                )
            )
        }

        // Joke
        if (matchesExactOrContains(lower, "joke", "chutkula", "funny", "hasao", "hasna")) {
            return Reply(
                pick(
                    "Teacher ne pucha: Battery kyun khatam hoti hai? Student bola: Sir, kyunki phone bhi humari tarah overthink karta hai!",
                    "Ek programmer grocery shop gaya. Wife boli: 1 litre doodh le aana, aur agar ande milein to 6 le aana. Woh 6 litre doodh le aaya — kyunki ande mil gaye the!",
                    "Phone bola charger se: Tumhare bina mera dil nahi lagta. Charger bola: Zyada pyaar mat kar, main to sirf 20 watt ka hoon!",
                    "Friend: Bhai tu itna offline kyun rehta hai? Main: Kyunki mere paas JARVIS hai, cloud walo ko data dene ka shauk nahi!"
                )
            )
        }

        // Motivation
        if (matchesExactOrContains(lower, "motivate", "motivation", "inspire", "quote", "himmat")) {
            return Reply(
                pick(
                    "Ek chhota step roz lo$nameSuffix — consistency hamesha perfection ko hara deti hai. Aaj ka focus lock karo, tum kar loge!",
                    "Sapne bade rakho aur distraction mute karo$nameSuffix. Jo mehnat aaj kar rahe ho, kal wahi tumhari superpower banegi.",
                    "Yaad rakho$nameSuffix, har master kabhi beginner tha. Bas rukna mat, aage badhte raho!"
                )
            )
        }

        // Affirmative / quick acknowledgment during dialogue
        if (lower in setOf("yes", "haan", "ha", "yeah", "yep", "sure", "okay", "ok", "theek hai", "accha")) {
            return Reply(
                pick(
                    "Haan bolo$nameSuffix, kya karna hai?",
                    "Sun raha hoon$nameSuffix, next command dijiye!",
                    "Ji bataiye$nameSuffix!"
                )
            )
        }

        // Help / what can you do
        if (matchesExactOrContains(lower, "what can you do", "kya kar sakte ho", "help", "madad", "commands")) {
            return Reply(
                "Main bahut kuch kar sakta hoon$nameSuffix! Jaise: koi bhi app kholna, torch, volume, brightness, silent/vibrate mode, " +
                    "music play/pause/next, Wi-Fi/Bluetooth settings, alarm, timer, reminder, note, expense tracker, habits, daily briefing, " +
                    "math calculations, calls (confirmation ke saath), aur PDF/photo read karna!"
            )
        }

        return null
    }

    private fun matchesExactOrContains(lower: String, vararg phrases: String): Boolean =
        phrases.any { lower == it || lower.contains(it) }

    private fun pick(vararg options: String): String =
        options[random.nextInt(options.size)]
}

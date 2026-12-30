package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppLanguage(val code: String, val displayLabel: String, val shortCode: String) {
    SOMALI("so", "Af Soomaali", "SO"),
    ENGLISH("en", "English", "EN");

    companion object {
        fun fromCode(raw: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: SOMALI
    }
}

enum class ChatTopic(val id: String) {
    GENERAL("general"),
    EDUCATION("education"),
    FOOTBALL("football");

    companion object {
        fun fromId(raw: String?): ChatTopic =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: GENERAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val preferredLanguage: String = AppLanguage.SOMALI.code,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val topic: String = ChatTopic.GENERAL.id,
    val language: String = AppLanguage.SOMALI.code,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val topic: String = ChatTopic.GENERAL.id,
    val hasImage: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class StarterPrompt(
    val topic: ChatTopic,
    val title: String,
    val prompt: String
)

data class FootballMatchRequest(
    val homeTeam: String,
    val awayTeam: String,
    val competition: String,
    val contextNotes: String
)

object AppCopy {
    fun tagline(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Caqli Soomaaliyeed, Jawaab Casri ah!"
        AppLanguage.ENGLISH -> "Somali Wisdom, Modern Answers!"
    }

    fun subtitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Kaaliyahaaga AI ee Af Soomaali & Ingiriisi — waxbarasho, aqoon guud, iyo falanqaynta kubadda cagta."
        AppLanguage.ENGLISH -> "Your bilingual Somali & English AI companion for education, general knowledge, and football analysis."
    }

    fun signInWithGoogle(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Ku soo gal Google"
        AppLanguage.ENGLISH -> "Sign in with Google"
    }

    fun newChat(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Wadahadal Cusub"
        AppLanguage.ENGLISH -> "New Chat"
    }

    fun conversations(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Wadahadalladii Hore"
        AppLanguage.ENGLISH -> "Recent Chats"
    }

    fun noConversationsYet(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Wali ma jiro wadahadal kaydsan. Bilow su'aashaada koowaad!"
        AppLanguage.ENGLISH -> "No saved conversations yet. Start your first question!"
    }

    fun signOut(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Ka bax"
        AppLanguage.ENGLISH -> "Sign out"
    }

    fun topicLabel(topic: ChatTopic, lang: AppLanguage): String = when (topic) {
        ChatTopic.GENERAL -> if (lang == AppLanguage.SOMALI) "Aqoon Guud" else "General"
        ChatTopic.EDUCATION -> if (lang == AppLanguage.SOMALI) "Waxbarasho" else "Education"
        ChatTopic.FOOTBALL -> if (lang == AppLanguage.SOMALI) "Kubadda" else "Football"
    }

    fun topicDescription(topic: ChatTopic, lang: AppLanguage): String = when (topic) {
        ChatTopic.GENERAL -> if (lang == AppLanguage.SOMALI) {
            "Taariikh, saynis, dhaqan & talo maalinle ah"
        } else {
            "History, science, culture & everyday guidance"
        }
        ChatTopic.EDUCATION -> if (lang == AppLanguage.SOMALI) {
            "Xisaab, fiisigis, luqado & casharro la fududeeyay"
        } else {
            "Math, science, languages & step-by-step tutoring"
        }
        ChatTopic.FOOTBALL -> if (lang == AppLanguage.SOMALI) {
            "Taatiko, isbarbardhig & sadaalin xog ku dhisan"
        } else {
            "Tactics, player comparisons & data-backed analysis"
        }
    }

    fun inputPlaceholder(topic: ChatTopic, lang: AppLanguage): String = when (topic) {
        ChatTopic.GENERAL -> if (lang == AppLanguage.SOMALI) "Wax weydii Dugaal Sadaali..." else "Ask Dugaal Sadaali anything..."
        ChatTopic.EDUCATION -> if (lang == AppLanguage.SOMALI) "Weydii su'aal waxbarasho ama sawir soo dir..." else "Ask a study question or attach a photo..."
        ChatTopic.FOOTBALL -> if (lang == AppLanguage.SOMALI) "Kulan ama ciyaaryahan falanqee..." else "Analyze a match or compare players..."
    }

    fun welcomeHeading(firstName: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> if (firstName.isNotBlank()) "Ku soo dhawoow, $firstName!" else "Ku soo dhawoow!"
        AppLanguage.ENGLISH -> if (firstName.isNotBlank()) "Welcome, $firstName!" else "Welcome back!"
    }

    fun thinkingLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Waa la fikirayaa..."
        AppLanguage.ENGLISH -> "Thinking..."
    }

    fun analyzeMatchButton(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Falanqee Kulan"
        AppLanguage.ENGLISH -> "Analyze Match"
    }

    fun deleteTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Tirtir wadahadalkan?"
        AppLanguage.ENGLISH -> "Delete this conversation?"
    }

    fun deleteBody(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Dhammaan fariimaha wadahadalkan waa la tirtiri doonaa."
        AppLanguage.ENGLISH -> "All messages in this conversation will be permanently removed."
    }

    fun cancel(lang: AppLanguage): String = if (lang == AppLanguage.SOMALI) "Jooji" else "Cancel"
    fun delete(lang: AppLanguage): String = if (lang == AppLanguage.SOMALI) "Tirtir" else "Delete"
    fun copied(lang: AppLanguage): String = if (lang == AppLanguage.SOMALI) "Waa la koobiyeeyay" else "Copied to clipboard"
    fun retry(lang: AppLanguage): String = if (lang == AppLanguage.SOMALI) "Isku day mar kale" else "Retry"
    fun imageAttached(lang: AppLanguage): String = if (lang == AppLanguage.SOMALI) "Sawir ku lifaaqan" else "Image attached"

    fun searchChats(lang: AppLanguage): String = when (lang) {
        AppLanguage.SOMALI -> "Raadi wadahadal..."
        AppLanguage.ENGLISH -> "Search chats..."
    }

    fun starterPrompts(topic: ChatTopic, lang: AppLanguage): List<StarterPrompt> = when (lang) {
        AppLanguage.SOMALI -> when (topic) {
            ChatTopic.GENERAL -> listOf(
                StarterPrompt(
                    ChatTopic.GENERAL,
                    "Taariikhda Soomaaliya",
                    "Ii soo koob marxaladaha ugu muhiimsan ee taariikhda Soomaaliya iyo ilbaxnimooyinkii hore."
                ),
                StarterPrompt(
                    ChatTopic.GENERAL,
                    "Faa'iidada AI",
                    "Sidee buu caqliga macmalka ah (AI) uga caawin karaa dhallinyarada Soomaaliyeed shaqada iyo horumarka?"
                ),
                StarterPrompt(
                    ChatTopic.GENERAL,
                    "Qor iimayl xirfadaysan",
                    "Ii qor iimayl rasmi ah oo aan shaqo ku codsanayo oo kooban oo xirfadaysan."
                )
            )
            ChatTopic.EDUCATION -> listOf(
                StarterPrompt(
                    ChatTopic.EDUCATION,
                    "Xisaab: Xeerka Pythagoras",
                    "Ii sharax xeerka Pythagoras tallaabo-tallaabo adigoo siinaya 2 tusaale oo fudud."
                ),
                StarterPrompt(
                    ChatTopic.EDUCATION,
                    "Bayoolaji: Photosynthesis",
                    "Maxay tahay Photosynthesis? Si fudud iigu sharax sida dhirta cuntada u samayso."
                ),
                StarterPrompt(
                    ChatTopic.EDUCATION,
                    "Barashada Ingiriisiga",
                    "I sii 10 eray oo muhiim ah oo Ingiriisi ah oo lagu isticmaalo wadahadalka maalinlaha ah iyo macnahooda Soomaaliga."
                )
            )
            ChatTopic.FOOTBALL -> listOf(
                StarterPrompt(
                    ChatTopic.FOOTBALL,
                    "Falanqaynta Qaab-ciyaareedka",
                    "Waa maxay farqiga taatiko ee u dhexeeya shaxda 4-3-3 iyo 4-2-3-1 kubadda casriga ah?"
                ),
                StarterPrompt(
                    ChatTopic.FOOTBALL,
                    "Isbarbardhig Ciyaaryahan",
                    "Falanqee qaab-ciyaareedka iyo xirfadda u dhaxaysa ciyaaryahan khadka dhexe oo difaac ah iyo mid weerar ah."
                ),
                StarterPrompt(
                    ChatTopic.FOOTBALL,
                    "Sadaalin & Falanqayn Kulan",
                    "Sidee loo qiimeeyaa fursadaha guusha koox ka hor kulan adag? Ii sharax xogta xG, cadaadiska iyo difaaca."
                )
            )
        }
        AppLanguage.ENGLISH -> when (topic) {
            ChatTopic.GENERAL -> listOf(
                StarterPrompt(
                    ChatTopic.GENERAL,
                    "Somali Heritage",
                    "Summarize key milestones in Somali history, maritime trade, and poetry traditions."
                ),
                StarterPrompt(
                    ChatTopic.GENERAL,
                    "Learn Smarter with AI",
                    "How can young professionals use AI tools practically for productivity and career growth?"
                ),
                StarterPrompt(
                    ChatTopic.GENERAL,
                    "Draft a Clear Email",
                    "Help me write a concise, professional email following up after a job interview."
                )
            )
            ChatTopic.EDUCATION -> listOf(
                StarterPrompt(
                    ChatTopic.EDUCATION,
                    "Pythagorean Theorem",
                    "Explain the Pythagorean theorem step-by-step with 2 easy practice examples and answers."
                ),
                StarterPrompt(
                    ChatTopic.EDUCATION,
                    "Photosynthesis Basics",
                    "Explain photosynthesis clearly for a high school student using a simple analogy."
                ),
                StarterPrompt(
                    ChatTopic.EDUCATION,
                    "Somali Phrase Guide",
                    "Teach me 8 useful everyday Somali phrases with pronunciation tips and English translations."
                )
            )
            ChatTopic.FOOTBALL -> listOf(
                StarterPrompt(
                    ChatTopic.FOOTBALL,
                    "4-3-3 vs 4-2-3-1",
                    "Break down the tactical strengths and weaknesses of a 4-3-3 versus a 4-2-3-1 formation."
                ),
                StarterPrompt(
                    ChatTopic.FOOTBALL,
                    "How xG Works",
                    "Explain Expected Goals (xG) and how analysts use it to predict future team performance."
                ),
                StarterPrompt(
                    ChatTopic.FOOTBALL,
                    "Champions League Tactics",
                    "What tactical adjustments help underdog teams beat high-pressing possession sides in knockout football?"
                )
            )
        }
    }

    fun formatMatchPrompt(req: FootballMatchRequest, lang: AppLanguage): String {
        val compLine = if (req.competition.isNotBlank()) req.competition else if (lang == AppLanguage.SOMALI) "Kulan Kubadda Cagta" else "Football Match"
        val notesLine = if (req.contextNotes.isNotBlank()) req.contextNotes else ""
        return if (lang == AppLanguage.SOMALI) {
            buildString {
                append("Fadlan ii samee falanqayn qoto dheer oo taatiko iyo sadaalin xog ku dhisan (oo aan khamaar ahayn) kulanka:\n")
                append("- Kooxda Guriga: ${req.homeTeam.trim()}\n")
                append("- Kooxda Martida: ${req.awayTeam.trim()}\n")
                append("- Tartanka: $compLine\n")
                if (notesLine.isNotBlank()) append("- Xog dheeraad ah: $notesLine\n")
                append("\nKu dar: (1) Qaab-ciyaareedka & taatikada la filayo, (2) Meelaha ay kooxuhu ku dagaallami doonaan (key battles), (3) Ciyaaryahannada saamaynta leh, (4) Qiimeynta fursadaha guusha (% qiyaas) iyo natiijo suurtagal ah.")
            }
        } else {
            buildString {
                append("Please provide a deep tactical preview and objective probability-based outlook (no gambling advice) for this match:\n")
                append("- Home Team: ${req.homeTeam.trim()}\n")
                append("- Away Team: ${req.awayTeam.trim()}\n")
                append("- Competition: $compLine\n")
                if (notesLine.isNotBlank()) append("- Context / Form Notes: $notesLine\n")
                append("\nInclude: (1) Likely tactical approach & formations, (2) Key midfield/flank battles, (3) Impact players to watch, (4) Estimated win/draw/loss probability outlook and likely scoreline.")
            }
        }
    }
}

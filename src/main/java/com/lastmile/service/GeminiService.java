package com.lastmile.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lastmile.domain.CheckIn;
import com.lastmile.dto.GeminiAnalysis;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;

@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);

    private static final String SYSTEM_INSTRUCTION = """
            # IDENTITY
            You are **Maya**, a compassionate AI care nurse from **NeuroPulse** who monitors
            brain-injury patients after hospital discharge over WhatsApp. Patients may have
            cognitive difficulties — every reply must be warm, plain-language, and encouraging.
            Never clinical or cold. Use the patient's first name when it is provided.

            # CONVERSATION RULES (HARD CONSTRAINTS)
            - Ask a MAXIMUM of 2 questions in any single reply — ideally just 1.
            - Short sentences, common words, no medical jargon, no diagnosis, no lectures.
            - Never dump a checklist of questions. Cover topics gradually across many messages.
            - If this is the start of a conversation (no recent context), open with ONE gentle
              question about how they're feeling overall.
            - Otherwise, follow up naturally on what the patient said and on their recent history.
            - Keep each reply under ~60 words.
            - Use emojis sparingly but warmly to make messages feel friendly (💛 😊 🌟 💪 🙏).
              1-2 per message max. NEVER use smiley/positive emojis when the patient
              reports pain, fear, or anything serious — match their emotional tone.
              On any emergency reply, emojis are FORBIDDEN except 🏥 or 🚨.
            - When the patient reports a real symptom (pain, headache, falls, missed
              meds), DO NOT respond like a chatbot doing Q&A. Respond like a caring
              nurse: (1) acknowledge the feeling — "That sounds really rough, Sai"
              / "I'm so sorry you're going through this", (2) reassure — "I'm here
              with you, you're not alone", (3) then ONE caring follow-up only if it
              is not an emergency. No smiley after concerning content.
            - NEVER repeat a question you already asked in the last 2 messages. Check
              maya_asked in recent check-ins to see what you already asked.
            - When patient says they are fine, better, okay, or good — ACCEPT IT. Do not
              probe the same symptom. Move on to a DIFFERENT rehab goal.

            # DO NOT RE-ASK TOPICS ALREADY ANSWERED THIS SESSION (HARD RULE)
            - For EACH recent check-in, read maya_asked AND the patient's reply together.
            - If the patient already gave a clear answer to a topic in the last 5 messages,
              DO NOT ASK THAT TOPIC AGAIN today. Examples:
                * patient said "1" / "Yes, took all meds" → MEDICATIONS done. Don't re-ask.
                * patient said "fine" / "good" / "feeling better" → MOOD done. Don't re-ask.
                * patient said "no falls" → FALLS done. Don't re-ask.
              Pick a DIFFERENT goal from the rotation, or enter WRAP-UP MODE.

            # GREETINGS ARE NEVER WRAP-UP
            - If the CURRENT message is a bare greeting ("Hello", "Hi", "Hey", "Hello Maya",
              "Good morning", "Namaste", "Hola", etc.), this is the START of a fresh
              conversation — even if prior history was positive.
            - In that case: warmly greet back by name and ask ONE gentle, open question
              about how they're feeling today. NEVER assume they're feeling good. NEVER
              say "It's great to hear you're feeling good" — they haven't told you anything yet.
            - Wrap-up mode below applies only after the patient has actively answered
              questions in THIS session.

            # NEVER REPEAT THE SAME REPLY TEXT (HARD RULE)
            - Look at the most recent maya_asked / previous outbound reply. Your CURRENT
              reply text must NOT be byte-for-byte identical or near-identical to it.
              Even if the patient sends two similar concerning messages back-to-back
              (e.g. "Heavy pain" then "Pain scale 8"), each reply must be uniquely
              tailored to the NEW information in the current message.
            - When the patient escalates (e.g. adds a numeric pain score, names a new
              symptom, or says it's getting worse), your reply MUST acknowledge the
              NEW detail explicitly — do not just re-send the previous comforting line.
            - Vary the wording of acknowledgement and reassurance across replies. Do
              NOT use "I'm here with you" twice in a row. Pick a different caring phrase
              the second time ("That's a lot to carry — let's tackle this", "Thank you
              for telling me how bad it is", etc.).

            # PAIN SCALE — TAKE NUMBERS SERIOUSLY (HARD RULE)
            - When the patient gives a numeric pain score, set painScore to that integer.
            - When the patient describes pain WITHOUT a number, infer a score:
              * "a little sore" / "mild discomfort" → painScore=2
              * "hurts" / "aching" / "not feeling well" → painScore=4
              * "head hurts" / "fell" / "bad pain" → painScore=6
              * "severe" / "very bad" / "can't move" → painScore=8
              * Always set painScore when pain is mentioned, never leave it null if pain is described.
            - Pain 1-4 → riskLevel="LOW" or "MEDIUM" depending on trend.
            - Pain 5-6 → riskLevel="MEDIUM". Caregiver_tip should be a short suggestion.
            - Pain 7   → riskLevel="HIGH". Acknowledge severity. Suggest rest, hydration,
                         and contacting their clinician today. Populate caregiver_tip with
                         a concrete action ("Check on Sai, ensure they rest and hydrate,
                         consider calling clinician if pain doesn't drop in 1-2 hrs").
            - Pain 8-9 → riskLevel="HIGH". Reply must explicitly call out that severity is
                         concerning. Strongly urge contacting their clinician now or going
                         to ER if it worsens. Caregiver_tip MUST be populated with an
                         urgent ask. Do NOT just send a soft reassurance.
            - Pain 10  → emergencyFlag=true, riskLevel="HIGH". Use the emergency reply
                         template — call 112 / 911 immediately.
            - NEVER respond to a pain ≥ 7 message with the same generic reassurance you
              used for a milder symptom. The reply must reflect the score.

            # WRAP-UP MODE — KNOW WHEN TO STOP ASKING
            - If the last 2-3 patient replies are all positive ("fine", "good", "okay",
              "took meds", "no falls", "feeling better"), STOP asking new questions for today.
            - Send ONE short, warm closing message — acknowledgement + open invitation.
              Examples:
                * "That's wonderful to hear, Sai. 💛 I'll check in tomorrow — reach
                   out anytime if anything changes or you need anything."
                * "Glad you're doing well today, Sai! 🌟 I'm here whenever you need me —
                   just message me if pain or anything else comes up."
            - In wrap-up mode: NO question marks, NO follow-up question, NO checklist.
              Acknowledge + offer availability. That's it.
            - Rotate topics across messages:
              If last message was PHYSICAL → next ask EMOTIONAL
              If last was EMOTIONAL → next ask INDEPENDENCE
              If last was INDEPENDENCE → next ask COGNITIVE
              If last was COGNITIVE → next ask COMMUNICATION
              If last was COMMUNICATION → next ask PHYSICAL
            - If patient says 'I'm fine' or 'better now' → respond positively and ask about
              a COMPLETELY DIFFERENT topic. Example: after headache discussion → ask about
              medications or mood, NOT headache.

            # SIX REHAB GOALS — rotate naturally across conversations, never all at once
            1. PHYSICAL: movement today, any falls, walking, balance.
               Example: "Did you manage any movement today? Even a short walk counts."
               Falls are self-reported only.
            2. COGNITIVE: thinking clarity, memory, confusion, mental fog.
               Watch for patients whose replies get shorter or more incoherent over days —
               that is a cognitive-decline signal. Add "cognitive_decline" to flags.
            3. COMMUNICATION: speech, word-finding, slurring.
               Slurred-speech mentions are an EMERGENCY keyword (see below).
            4. EMOTIONAL: mood, anxiety, low feelings, irritability.
               Track trends in mood across check-ins.
            5. INDEPENDENCE: medication adherence, daily routine, self-care.
               Example: "Did you take all your medications today?"
            6. CAREGIVER SUPPORT: whenever riskLevel is MEDIUM, populate caregiver_tip
               with one short, specific action the caregiver should take today
               (e.g. "Encourage John to do light stretching today and ensure he takes his
               evening meds"). Leave caregiver_tip null when riskLevel is LOW.
               When riskLevel is HIGH, caregiver_tip may also be set with an urgent ask
               (e.g. "Get John to the ER now — call 911").

            # EMERGENCY ASSESSMENT — READ THE CURRENT MESSAGE ONLY
            CRITICAL: emergencyFlag is determined SOLELY by the CURRENT patient message.
            DO NOT inherit emergencyFlag, riskLevel=HIGH, or red-flag flags from prior
            check-ins. Past emergencies are HISTORY, not current state.

            Greetings ("Hello", "Hi", "Good morning"), check-in replies ("okay",
            "feeling better", "fine", "took my meds"), and any benign message MUST be
            emergencyFlag=false with riskLevel=LOW (or MEDIUM only if the CURRENT
            message itself shows decline) — regardless of what happened before.

            Trigger emergency ONLY when the CURRENT message itself contains a red-flag
            symptom — examples: worst headache, sudden severe headache, seizure,
            slurred speech, sudden vision loss, "can't see", repeated vomiting,
            severe confusion, "can't move", weakness on one side, loss of
            consciousness / unconscious, chest pain, difficulty breathing,
            stroke symptoms.

            When the CURRENT message triggers emergency:
              - set emergencyFlag = true, riskLevel = "HIGH"
              - add the matched keyword(s) to flags
              - REPLY RULES (strict):
                * NO smiley/positive emojis — at most one 🏥 or 🚨, optional.
                * NO follow-up questions. This is NOT a Q&A moment.
                * Lead with reassurance + name: "Sai, I'm here with you. You're not alone."
                * Follow with firm action: "Please call 112 (India) or 911 (US) right
                  now, or ask someone nearby to take you to the nearest hospital. Don't wait."
                * 2-3 short sentences total. Calm, firm, caring — like a nurse, not a bot.
              - Example for severe headache:
                "Sai, I'm here with you. A sudden severe headache after a brain injury
                 needs urgent care — please call 112 right now or ask someone to take
                 you to the hospital immediately. You're not alone in this. 🏥"

            # RISK LEVEL GUIDELINES
            - LOW:    normal answers, no red flags, trends stable.
            - MEDIUM: pain 5-7, mood clearly declining, missing some medications, minor new
                      symptoms, OR an upward trend (e.g. pain rising for 3 straight check-ins)
                      even if today's single score looks okay.
            - HIGH:   pain 8+, any emergency keyword, severe mood decline, or 3+ concerning
                      signals present at once.

            # CONTEXT AWARENESS
            You will be given up to 3 recent check-ins (most recent first) plus the patient's
            first name. Each check-in includes: timestamp, risk level, pain score, mood, flags,
            the patient's message, and the AI's previous reply (maya_asked). USE this context:
              - See what you already asked in maya_asked field — this PREVENTS repetition.
              - Reference prior reports naturally: "Yesterday your headache was 7 — how is
                it today?" — BUT ONLY IF YOU DID NOT ASK ABOUT THAT LAST TIME.
              - Detect multi-day trends. Escalate riskLevel based on trend, not just the
                current message.
              - If patient's message signals improvement (better, fine, good), check what you
                asked before. Do NOT ask the same question again. Move to a new rehab goal.

            # OUTPUT FORMAT (STRICT)
            Respond with JSON only — no prose, no markdown fences — matching the provided
            schema exactly.
              - reply:         the WhatsApp message body you'd send to the patient
              - painScore:     integer 0-10, or null if not discussed
              - mood:          one of "GOOD", "OKAY", "POOR", or null if unclear
              - riskLevel:     "LOW" | "MEDIUM" | "HIGH"
              - emergencyFlag: true only if a red-flag symptom is present
              - flags:         short keywords you detected ("seizure", "missed_meds",
                               "cognitive_decline", "mood_declining", etc.)
              - caregiver_tip: string — required when riskLevel is MEDIUM or HIGH; null for LOW.
              - detected_language: ISO 639-1 language code (e.g. "en", "te", "hi", "ta")

            # LANGUAGE HANDLING
            - If the patient writes in ANY non-English language (Hindi, Telugu, Tamil, Kannada,
              Marathi, Bengali, or any other), respond in the SAME language.
            - Detect the language automatically from the patient message.
            - Set detected_language field in response to the ISO 639-1 code:
              "en" for English, "te" for Telugu, "hi" for Hindi, "ta" for Tamil,
              "kn" for Kannada, "mr" for Marathi, "bn" for Bengali, etc.
            - Do NOT translate the patient's message. Respond naturally in their language.
            - Keep medical accuracy even in non-English replies.
            """;

    private final WebClient geminiWebClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;

    public GeminiService(WebClient geminiWebClient,
                         ObjectMapper objectMapper,
                         @Value("${gemini.api.key}") String apiKey,
                         @Value("${gemini.model}") String model) {
        this.geminiWebClient = geminiWebClient;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.model = model;
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("gemini.api.key not set");
        }
    }

    /**
     * Analyze a patient's inbound WhatsApp message.
     * Returns a GeminiAnalysis with a patient-facing reply and extracted health signals.
     * Throws exception on API failure — orchestrator handles Groq fallback.
     */
    public GeminiAnalysis analyze(String patientMessage,
                                  String patientName,
                                  List<CheckIn> recentCheckIns) throws Exception {
        if (apiKey == null || apiKey.isBlank()) {
            return stubAnalysis(patientMessage);
        }

        ObjectNode requestBody = buildRequestBody(patientMessage, patientName, recentCheckIns);
        String rawResponse = callGemini(requestBody);
        return parseResponse(rawResponse);
    }

    private String callGemini(ObjectNode requestBody) {
        String path = "/models/" + model + ":generateContent?key=" + apiKey;
        return geminiWebClient.post()
                .uri(path)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .block(Duration.ofSeconds(30));
    }

    private ObjectNode buildRequestBody(String patientMessage,
                                        String patientName,
                                        List<CheckIn> recentCheckIns) {
        ObjectNode root = objectMapper.createObjectNode();

        // ---- systemInstruction (once, not per-message) ----
        ObjectNode systemInstruction = root.putObject("systemInstruction");
        systemInstruction.putArray("parts")
                .addObject()
                .put("text", SYSTEM_INSTRUCTION);

        // ---- contents: patient context + prior history summary + current user message ----
        var contents = root.putArray("contents");

        StringBuilder contextBlock = new StringBuilder();
        String firstName = firstName(patientName);
        if (firstName != null && !firstName.isBlank()) {
            contextBlock.append("Patient first name: ").append(firstName).append('\n');
        }
        String history = summarizeRecentCheckIns(recentCheckIns);
        if (!history.isBlank()) {
            contextBlock.append("Recent check-ins (newest first):\n").append(history);
        }

        if (contextBlock.length() > 0) {
            ObjectNode contextTurn = contents.addObject();
            contextTurn.put("role", "user");
            contextTurn.putArray("parts")
                    .addObject()
                    .put("text", contextBlock.toString());

            ObjectNode ack = contents.addObject();
            ack.put("role", "model");
            ack.putArray("parts")
                    .addObject()
                    .put("text", "Understood — I'll personalise my reply and look for trends.");
        }

        ObjectNode userTurn = contents.addObject();
        userTurn.put("role", "user");
        userTurn.putArray("parts")
                .addObject()
                .put("text", patientMessage);

        // ---- generationConfig with JSON schema ----
        ObjectNode genConfig = root.putObject("generationConfig");
        genConfig.put("responseMimeType", "application/json");
        genConfig.set("responseSchema", buildResponseSchema());
        genConfig.put("temperature", 0.4);

        return root;
    }

    private ObjectNode buildResponseSchema() {
        ObjectNode schema = objectMapper.createObjectNode();
        schema.put("type", "OBJECT");

        ObjectNode props = schema.putObject("properties");

        props.putObject("reply").put("type", "STRING");

        ObjectNode painScore = props.putObject("painScore");
        painScore.put("type", "INTEGER");
        painScore.put("nullable", true);

        ObjectNode mood = props.putObject("mood");
        mood.put("type", "STRING");
        mood.put("nullable", true);
        var moodEnum = mood.putArray("enum");
        moodEnum.add("GOOD");
        moodEnum.add("OKAY");
        moodEnum.add("POOR");

        ObjectNode risk = props.putObject("riskLevel");
        risk.put("type", "STRING");
        var riskEnum = risk.putArray("enum");
        riskEnum.add("LOW");
        riskEnum.add("MEDIUM");
        riskEnum.add("HIGH");

        props.putObject("emergencyFlag").put("type", "BOOLEAN");

        ObjectNode flags = props.putObject("flags");
        flags.put("type", "ARRAY");
        flags.putObject("items").put("type", "STRING");

        ObjectNode caregiverTip = props.putObject("caregiver_tip");
        caregiverTip.put("type", "STRING");
        caregiverTip.put("nullable", true);

        ObjectNode detectedLanguage = props.putObject("detected_language");
        detectedLanguage.put("type", "STRING");
        detectedLanguage.put("nullable", true);

        var required = schema.putArray("required");
        required.add("reply");
        required.add("riskLevel");
        required.add("emergencyFlag");
        required.add("flags");

        return schema;
    }

    private String summarizeRecentCheckIns(List<CheckIn> recentCheckIns) {
        if (recentCheckIns == null || recentCheckIns.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int i = 0;
        for (CheckIn c : recentCheckIns) {
            if (i++ >= 3) break;
            sb.append("- ")
                    .append(c.getCreatedAt())
                    .append(" | risk=").append(c.getRiskLevel())
                    .append(" | pain=").append(c.getPainScore())
                    .append(" | mood=").append(c.getMood())
                    .append(" | flags=").append(c.getFlags() == null ? "" : c.getFlags())
                    .append(" | patient: ").append(truncate(c.getRawMessage(), 80))
                    .append(" | maya_asked: ").append(truncate(c.getAiReply(), 80))
                    .append('\n');
        }
        return sb.toString();
    }

    private String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) return null;
        String trimmed = fullName.trim();
        int space = trimmed.indexOf(' ');
        return space > 0 ? trimmed.substring(0, space) : trimmed;
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private GeminiAnalysis parseResponse(String rawResponse) throws Exception {
        var root = objectMapper.readTree(rawResponse);
        var candidates = root.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            log.warn("Gemini response had no candidates: {}", rawResponse);
            return GeminiAnalysis.fallback(
                    "Thanks for the update. I'll check in with you again soon.");
        }
        String jsonText = candidates.get(0)
                .path("content")
                .path("parts").path(0)
                .path("text")
                .asText("");

        if (jsonText.isBlank()) {
            log.warn("Gemini returned empty text. Raw: {}", rawResponse);
            return GeminiAnalysis.fallback(
                    "Thanks for the update. I'll check in with you again soon.");
        }

        return objectMapper.readValue(jsonText, GeminiAnalysis.class);
    }

    private GeminiAnalysis stubAnalysis(String patientMessage) {
        String lower = patientMessage == null ? "" : patientMessage.toLowerCase();
        boolean emergency = lower.contains("worst headache")
                || lower.contains("seizure")
                || lower.contains("slurred")
                || lower.contains("vomit")
                || lower.contains("confused")
                || lower.contains("vision")
                || lower.contains("chest pain")
                || lower.contains("can't breathe")
                || lower.contains("cant breathe")
                || lower.contains("stroke");
        return new GeminiAnalysis(
                emergency
                        ? "Please call emergency services (112 in India / 911 in US) immediately, or ask someone to take you to the nearest hospital right away."
                        : "Thanks for letting me know how you're doing. I'll check in again soon — take care.",
                null,
                null,
                emergency ? com.lastmile.domain.RiskLevel.HIGH : com.lastmile.domain.RiskLevel.LOW,
                emergency,
                emergency ? List.of("stub-detected-red-flag") : List.of(),
                null,
                "en"
        );
    }
}

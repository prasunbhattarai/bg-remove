package com.udaan.research.studio;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Turns the analysis into "what's working / what to post" with simple, transparent rules: ideas are
 * built from winning hooks, real audience questions and rising searches. No extra AI service or key.
 */
public final class Suggestions {

    private final ObjectMapper mapper;

    public Suggestions(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /** Evidence the rules work from. */
    public record Evidence(StudioRequest request, ArrayNode trends, ArrayNode patterns, ArrayNode winners,
                           ArrayNode losers, ObjectNode comments, ArrayNode instagramTop) {
    }

    public ObjectNode byRules(Evidence e) {
        ObjectNode out = mapper.createObjectNode();
        out.put("writer", "rules");
        ArrayNode working = out.putArray("working");
        ArrayNode notWorking = out.putArray("notWorking");
        long losersSeen = 0;
        for (JsonNode l : e.losers()) {
            if (l.path("breakdown").isObject() && !l.path("breakdown").has("offTarget")) {
                losersSeen++;
            }
        }
        for (JsonNode p : e.patterns()) {
            long diff = p.path("difference").asLong();
            String line = p.path("feature").asText() + ": " + p.path("winnersPct").asLong() + "% of winners vs "
                    + p.path("losersPct").asLong() + "% of under-performers";
            if (diff >= 25 && p.path("winnersPct").asLong() >= 30 && working.size() < 6) {
                working.addObject().put("pattern", p.path("feature").asText()).put("evidence", line);
            } else if (diff <= -40 && losersSeen >= 3 && notWorking.size() < 5) {
                notWorking.addObject().put("pattern", p.path("feature").asText()).put("evidence", line);
            }
        }
        if (losersSeen < 3) {
            notWorking.addObject().put("pattern", "Not enough under-performers watched to say")
                    .put("evidence", "Only " + losersSeen + " under-performing videos were analysed; raise \"Losers to watch\" to 3 or more.");
        }
        ArrayNode asks = out.putArray("audienceAsks");
        e.comments().path("questions").forEach(q -> {
            if (asks.size() < 8) {
                asks.add(q.path("text").asText());
            }
        });

        String cta = e.request().clientName().isBlank() ? "DM us" : "DM " + e.request().clientName();
        ArrayNode ideas = out.putArray("ideas");
        int n = 0;
        for (JsonNode w : e.winners()) {
            JsonNode b = w.path("breakdown");
            // Skip videos whose comments show the views come from outside the target audience.
            boolean wrongAudience = w.path("audience").path("verdict").asText().startsWith("warning");
            if (b.isMissingNode() || b.has("offTarget") || wrongAudience || n >= 4) {
                continue;
            }
            n++;
            ObjectNode i = ideas.addObject();
            String fmt = b.path("format").asText("");
            i.put("title", "Your own version of a winning " + (fmt.isBlank() || "other".equals(fmt) ? "video" : fmt)
                    + " (" + w.path("score").asDouble() + "× its search)");
            i.put("basedOn", w.path("url").asText());
            i.put("hook", "Adapt this opening: " + b.path("hookText").asText());
            i.put("format", b.path("format").asText() + (b.path("hasSpeech").asBoolean() ? ", with voice" : ", music-driven")
                    + (b.path("onScreenText").asText().isBlank() ? "" : ", text on screen"));
            i.put("length", Math.max(8, b.path("seconds").asInt()) + " s");
            i.put("script", b.path("summary").asText() + " → Re-film it with " + e.request().clientName()
                    + "'s own space, members and trainer for: " + e.request().goal());
            i.put("cta", cta + (e.request().location().isBlank() ? "" : " · " + e.request().location()));
        }
        int q = 0;
        for (JsonNode question : e.comments().path("questions")) {
            if (q++ >= 3) {
                break;
            }
            ObjectNode i = ideas.addObject();
            i.put("title", "Answer a real viewer question");
            i.put("basedOn", "Comment: \"" + question.path("text").asText() + "\"");
            i.put("hook", "Show the comment on screen, then answer it in the first 3 s");
            i.put("format", "Reply-to-comment: talking + quick demo");
            i.put("length", "15–25 s");
            i.put("script", "Answer clearly in 2–3 steps; show the exercise or the place.");
            i.put("cta", "Ask your next question in the comments");
        }
        int t = 0;
        for (JsonNode term : e.trends()) {
            JsonNode list = term.path("rising").size() > 0 ? term.path("rising") : term.path("top");
            for (JsonNode query : list) {
                if (t++ >= 3) {
                    break;
                }
                ObjectNode i = ideas.addObject();
                i.put("title", "Video for a search people make: \"" + query.path("query").asText() + "\"");
                i.put("basedOn", "Google Trends (" + e.request().trendsGeo() + "): " + query.path("value").asText());
                i.put("hook", "Text on screen: \"" + query.path("query").asText() + "?\"");
                i.put("format", "Short answer / demo with text on screen");
                i.put("length", "15–20 s");
                i.put("script", "Answer the search in under 20 s, then show where " + e.request().clientName() + " helps.");
                i.put("cta", cta);
            }
        }
        out.putArray("cautions");
        return out;
    }
}

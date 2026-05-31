package com.courttrack.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class WorkflowPredefs {
    // Valid formalized statuses
    public static final List<String> STATUSES = List.of(
        "Registered", "Mention", "Hearing", "Ruling", "Appeal", "Closed"
    );

    private static final Map<String, List<String>> TRANSITION_NOTES = Map.of(
        "Registered", List.of(
            "Case registered and file opened for administrative actions.",
            "New case filed and assigned case number.",
            "Case details indexed and files prepared for registry sorting."
        ),
        "Mention", List.of(
            "Case scheduled for mention to confirm compliance with directions.",
            "File retrieved and placed before magistrate for mention.",
            "Adjourned for mention to allow parties to file documents.",
            "Mention scheduled to settle interlocutory applications.",
            "Case listed for mention on application for bail/bond."
        ),
        "Hearing", List.of(
            "Case scheduled for hearing of the main application.",
            "Hearing commenced; testimony of witness being recorded.",
            "Hearing adjourned due to absence of prosecution witness.",
            "Defence case opened and hearing of witnesses scheduled.",
            "Submissions filed by parties; hearing adjourned for judgment date."
        ),
        "Ruling", List.of(
            "Case scheduled for delivery of ruling.",
            "Ruling prepared and delivered to parties.",
            "Ruling delivery deferred to a future date.",
            "Interim ruling delivered; directions given on main suit."
        ),
        "Appeal", List.of(
            "Notice of appeal filed against the lower court decision.",
            "Record of appeal prepared and forwarded to High Court.",
            "Directions issued on the filing of appeal submissions."
        ),
        "Closed", List.of(
            "Case closed following delivery of final judgment.",
            "Case dismissed for want of prosecution.",
            "Case settled out of court; consent signed by both parties.",
            "Accused discharged/acquitted of all charges."
        )
    );

    public static List<String> getShuffledNotesFor(String status) {
        List<String> notes = TRANSITION_NOTES.get(status);
        if (notes == null || notes.isEmpty()) {
            return List.of("Stage changed to " + status + ".");
        }
        List<String> shuffled = new ArrayList<>(notes);
        Collections.shuffle(shuffled);
        return shuffled;
    }

    /**
     * Maps legacy database status values to the new formalized workflow statuses.
     */
    public static String mapStatus(String s) {
        if (s == null) return "Registered";
        return switch (s) {
            case "OPEN"      -> "Registered";
            case "CLOSED"    -> "Closed";
            case "Active"    -> "Mention";
            case "Pending"   -> "Hearing";
            case "Review"    -> "Ruling";
            case "ADJOURNED" -> "Hearing";
            case "DISMISSED" -> "Closed";
            case "SETTLED"   -> "Closed";
            default          -> s; // already new format or unknown
        };
    }

    /**
     * Checks if a transition from one status to another is valid.
     * Enforces that cases cannot jump from Mention directly to Closed.
     */
    public static boolean isValidTransition(String from, String to) {
        if (from == null || to == null) return true;
        
        String normFrom = mapStatus(from);
        String normTo = mapStatus(to);
        
        if (normFrom.equals(normTo)) {
            return true; // no change is always valid
        }
        
        // Strict workflow check: "can't jump from MENTION to CLOSED"
        if ("Mention".equalsIgnoreCase(normFrom) && "Closed".equalsIgnoreCase(normTo)) {
            return false;
        }
        
        return true;
    }
}


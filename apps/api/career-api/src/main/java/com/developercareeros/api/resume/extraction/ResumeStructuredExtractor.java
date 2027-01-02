package com.developercareeros.api.resume.extraction;

import com.developercareeros.api.resume.dto.ResumeCertification;
import com.developercareeros.api.resume.dto.ResumeEducation;
import com.developercareeros.api.resume.dto.ResumePersonalDetails;
import com.developercareeros.api.resume.dto.ResumeProject;
import com.developercareeros.api.resume.dto.ResumeStructuredContent;
import com.developercareeros.api.resume.dto.ResumeWorkExperience;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ResumeStructuredExtractor {
    private static final Pattern EMAIL =
            Pattern.compile("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE =
            Pattern.compile("(?:\\+?\\d{1,3}[ -]?)?(?:\\(?\\d{3}\\)?[ -]?){1,2}\\d{3,4}");
    private static final Pattern LINKEDIN =
            Pattern.compile("https?://(?:www\\.)?linkedin\\.com/[^\\s]+",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern GITHUB =
            Pattern.compile("https?://(?:www\\.)?github\\.com/[^\\s]+",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME =
            Pattern.compile("\\p{Lu}[\\p{L}'’.\\-]*(?:\\s+\\p{Lu}[\\p{L}'’.\\-]*){0,4}");

    public ResumeStructuredContent extract(String rawText) {
        if (rawText == null) rawText = "";
        Map<String, String> sections = sections(rawText);
        List<String> lines = Arrays.stream(rawText.split("\\R"))
                .map(String::trim)
                .filter(line -> !line.isEmpty())
                .toList();

        ResumePersonalDetails personal = personal(lines);
        String summary = sections.get("summary");
        List<String> skills = skills(sections);
        List<ResumeWorkExperience> work = workExperience(
                firstAvailable(sections.get("experience"),
                        sections.get("work experience"))
        );
        List<ResumeProject> projects = projects(sections.get("projects"));
        List<ResumeEducation> education = education(sections.get("education"));
        List<ResumeCertification> certifications =
                certifications(firstAvailable(sections.get("certifications"),
                        sections.get("certification")));

        return new ResumeStructuredContent(
                personal,
                summary,
                skills,
                work,
                projects,
                education,
                certifications
        );
    }

    private static ResumePersonalDetails personal(List<String> lines) {
        String all = String.join("\n", lines);
        String name = null;
        if (!lines.isEmpty()) {
            String candidate = lines.getFirst();
            if (!isHeading(candidate) && NAME.matcher(candidate).matches()) {
                name = candidate;
            }
        }
        return new ResumePersonalDetails(
                name,
                firstMatch(EMAIL, all),
                firstMatch(PHONE, all),
                null,
                firstMatch(LINKEDIN, all),
                firstMatch(GITHUB, all)
        );
    }

    private static Map<String, String> sections(String text) {
        Map<String, String> result = new LinkedHashMap<>();
        String current = null;
        StringBuilder buffer = new StringBuilder();
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            String heading = normalizeHeading(trimmed);
            if (isHeading(trimmed) && heading != null) {
                putSection(result, current, buffer);
                buffer.setLength(0);
                current = heading;
            } else if (current != null) {
                buffer.append(trimmed).append('\n');
            }
        }
        putSection(result, current, buffer);
        return result;
    }

    private static void putSection(Map<String, String> result,
                                   String heading,
                                   StringBuilder text) {
        if (heading == null) return;
        String value = text.toString().trim();
        if (!value.isEmpty()) result.putIfAbsent(heading, value);
    }

    private static String normalizeHeading(String line) {
        if (line == null) return null;
        String lower = line.toLowerCase(Locale.ROOT)
                .replaceAll("[:_-]+$", "")
                .trim();
        if (lower.matches("professional summary|summary|profile")) return "summary";
        if (lower.matches("skills|technical skills|core skills")) return "skills";
        if (lower.matches("experience|work experience|employment|professional experience"))
            return "experience";
        if (lower.matches("projects|project experience")) return "projects";
        if (lower.matches("education|academic background")) return "education";
        if (lower.matches("certifications|certification|licenses"))
            return "certifications";
        return null;
    }

    private static boolean isHeading(String line) {
        return normalizeHeading(line) != null;
    }

    private static List<String> skills(Map<String, String> sections) {
        String text = firstAvailable(sections.get("skills"), "");
        if (text == null || text.isBlank()) return List.of();
        String[] tokens = text.split("[,;\\n|]");
        List<String> skills = new ArrayList<>();
        for (String token : tokens) {
            String value = token.replaceAll("^[-*•]\\s*", "").trim();
            if (!value.isEmpty() && value.length() <= 100 && !skills.contains(value)) {
                skills.add(value);
            }
        }
        return List.copyOf(skills);
    }

    private static List<ResumeWorkExperience> workExperience(String text) {
        if (text == null || text.isBlank()) return List.of();
        List<ResumeWorkExperience> result = new ArrayList<>();
        for (String block : splitBlocks(text)) {
            result.add(new ResumeWorkExperience(null, null, null, null, block, block));
        }
        return List.copyOf(result);
    }

    private static List<ResumeProject> projects(String text) {
        if (text == null || text.isBlank()) return List.of();
        List<ResumeProject> result = new ArrayList<>();
        for (String block : splitBlocks(text)) {
            result.add(new ResumeProject(null, block, block));
        }
        return List.copyOf(result);
    }

    private static List<ResumeEducation> education(String text) {
        if (text == null || text.isBlank()) return List.of();
        List<ResumeEducation> result = new ArrayList<>();
        for (String block : splitBlocks(text)) {
            result.add(new ResumeEducation(null, null, null, null, null, block));
        }
        return List.copyOf(result);
    }

    private static List<ResumeCertification> certifications(String text) {
        if (text == null || text.isBlank()) return List.of();
        List<ResumeCertification> result = new ArrayList<>();
        for (String block : splitBlocks(text)) {
            result.add(new ResumeCertification(block, null, null, block));
        }
        return List.copyOf(result);
    }

    private static List<String> splitBlocks(String text) {
        return Arrays.stream(text.split("\\n\\s*\\n|(?m)^[-*•]\\s+"))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private static String firstMatch(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group().trim() : null;
    }

    private static String firstAvailable(String first, String fallback) {
        if (first != null && !first.isBlank()) return first.trim();
        if (fallback != null && !fallback.isBlank()) return fallback.trim();
        return null;
    }
}

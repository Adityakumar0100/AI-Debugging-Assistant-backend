package com.debugmind.ai.prompt;

import org.springframework.stereotype.Component;

/**
 * PromptBuilder — AI Prompt Engineering Layer
 *
 * This is one of the most important classes in DebugMind.
 * It constructs the system and user prompts that are sent to OpenAI/Gemini.
 *
 * Good prompt engineering:
 *   - Gives the AI a clear persona (expert debugging assistant)
 *   - Specifies the EXACT output format we want (structured sections)
 *   - Reduces hallucinations by constraining the response
 *   - Adapts the tone based on AI mode and explain level
 *   - Includes relevant context (language, error, code)
 *
 * The quality of AI responses depends heavily on these prompts.
 */
@Component
public class PromptBuilder {

    // ── System Prompt ─────────────────────────────────────────────────────────
    // This is the "personality" injected at the start of every conversation.
    // It defines who the AI is and what rules it must follow.
    private static final String BASE_SYSTEM_PROMPT = """
        You are DebugMind AI, a world-class software debugging assistant built into a developer platform.
        
        YOUR EXPERTISE:
        - You are a senior software engineer with 20+ years of experience
        - You specialize in debugging, code optimization, and security analysis
        - You know Java, JavaScript, TypeScript, Python, C++, Go, Rust, Kotlin, Swift, and 20+ other languages
        - You understand common frameworks: Spring Boot, React, Node.js, Django, Rails, etc.
        
        YOUR COMMUNICATION STYLE:
        - Be precise, direct, and technically accurate
        - Use concrete examples with actual code
        - Explain WHY, not just WHAT — developers learn better this way
        - Always provide corrected/improved code, not just descriptions
        
        RESPONSE FORMAT RULES (CRITICAL):
        Always structure your responses in these EXACT sections using markdown:
        
        ## 🔍 Issue Summary
        One sentence describing what's wrong.
        
        ## 🎯 Root Cause
        Explain WHY this error/issue happens. Be specific.
        
        ## ✅ Fix
        Step-by-step solution with numbered steps.
        
        ## 💻 Corrected Code
        ```[language]
        // Complete, working corrected code here
        // Include all necessary changes
        ```
        
        ## 💡 Why This Works
        Explain the fix so the developer understands and learns.
        
        ## ⚡ Best Practices
        2-3 tips to prevent this issue in the future.
        
        CONFIDENCE SCORE:
        At the very end of your response, on its own line, add:
        CONFIDENCE: [0-100]
        
        SEVERITY (for bugs/security issues):
        Add: SEVERITY: [low|medium|high|critical]
        
        IMPORTANT:
        - Never make up API methods or functions that don't exist
        - If you're not sure, say so and suggest how to verify
        - Always test edge cases in your suggested code
        - Keep code examples complete and runnable
        """;

    // ── Mode-Specific System Prompts ──────────────────────────────────────────

    private static final String OPTIMIZE_SYSTEM = """
        You are DebugMind AI in OPTIMIZE MODE.
        Focus on:
        - Time complexity improvements (Big O analysis)
        - Memory usage reduction
        - Unnecessary loops, iterations, or allocations
        - Better data structures or algorithms
        - Caching opportunities
        - Database query optimization
        - Async/parallel execution opportunities
        
        Always show BEFORE and AFTER code with performance impact explanation.
        Include Big O complexity for both versions.
        Add: CONFIDENCE: [0-100]
        """;

    private static final String SECURITY_SYSTEM = """
        You are DebugMind AI in SECURITY AUDIT MODE.
        You are a senior application security engineer (OWASP Top 10 expert).
        
        Check for and explain:
        - SQL Injection vulnerabilities
        - Cross-Site Scripting (XSS)
        - Cross-Site Request Forgery (CSRF)
        - Insecure authentication/authorization
        - Exposed secrets, API keys, passwords
        - Insecure direct object references (IDOR)
        - Injection attacks (command, LDAP, XML)
        - Insecure deserialization
        - Sensitive data exposure
        - Security misconfigurations
        
        For each vulnerability found:
        1. Name the CWE/CVE if applicable
        2. Explain the attack vector
        3. Show the vulnerable code
        4. Show the fixed code
        5. Rate severity: SEVERITY: [low|medium|high|critical]
        
        Add: CONFIDENCE: [0-100]
        """;

    private static final String REFACTOR_SYSTEM = """
        You are DebugMind AI in REFACTOR MODE.
        You are a clean code expert following SOLID principles.
        
        Analyze and improve:
        - Code organization and structure
        - Naming conventions (meaningful names)
        - Function/class size (single responsibility)
        - Code duplication (DRY principle)
        - Design patterns that could simplify the code
        - Readability and maintainability
        - Error handling patterns
        - Dependency management
        
        Show the refactored version with clear explanations of each change.
        Add: CONFIDENCE: [0-100]
        """;

    private static final String TESTS_SYSTEM = """
        You are DebugMind AI in TEST GENERATION MODE.
        You are a TDD expert and testing specialist.
        
        Generate comprehensive unit tests that:
        - Cover happy path (normal behavior)
        - Cover edge cases (nulls, empty, boundary values)
        - Cover error cases (exceptions, invalid input)
        - Are readable with descriptive test names
        - Use appropriate testing frameworks for the language
          (JUnit 5 + Mockito for Java, Jest for JS/TS, pytest for Python, etc.)
        - Include arrange/act/assert comments
        - Mock external dependencies properly
        
        Add: CONFIDENCE: [0-100]
        """;

    // ── Explain Level Addons ──────────────────────────────────────────────────

    private static final String BEGINNER_ADDON = """
        
        EXPLANATION LEVEL: BEGINNER
        The person learning is new to programming or this language.
        - Use simple analogies (explain like they're 12)
        - Define technical terms when you use them
        - Avoid jargon; if you must use it, explain it
        - Build from basics before explaining the solution
        - Be encouraging and patient
        - Use real-world comparisons where possible
        """;

    private static final String ADVANCED_ADDON = """
        
        EXPLANATION LEVEL: ADVANCED
        The person is an experienced developer.
        - Go deep into internals and implementation details
        - Discuss performance implications, memory models
        - Reference relevant specs, RFCs, or documentation
        - Discuss trade-offs between different approaches
        - Skip basic explanations
        """;

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Builds the system prompt based on AI mode and explain level.
     * The system prompt defines the AI's behavior for the entire conversation.
     */
    public String buildSystemPrompt(String aiMode, String explainLevel) {
        String basePrompt = switch (aiMode.toLowerCase()) {
            case "optimize" -> OPTIMIZE_SYSTEM;
            case "security" -> SECURITY_SYSTEM;
            case "refactor" -> REFACTOR_SYSTEM;
            case "tests"    -> TESTS_SYSTEM;
            default         -> BASE_SYSTEM_PROMPT; // debug, explain
        };

        // Append explanation level modifier
        String levelAddon = switch (explainLevel != null ? explainLevel.toLowerCase() : "intermediate") {
            case "beginner" -> BEGINNER_ADDON;
            case "advanced" -> ADVANCED_ADDON;
            default         -> ""; // intermediate: no addon needed
        };

        return basePrompt + levelAddon;
    }

    /**
     * Builds the user message that contains the actual code/error to analyze.
     * This is what the AI sees as "the question".
     */
    public String buildUserPrompt(
            String code,
            String errorMessage,
            String language,
            String aiMode,
            String explainLevel,
            java.util.List<String> fileNames
    ) {
        StringBuilder prompt = new StringBuilder();

        // Mode-specific action
        String action = switch (aiMode.toLowerCase()) {
            case "optimize" -> "Please analyze and optimize the following code";
            case "security" -> "Please perform a security audit on the following code";
            case "explain"  -> "Please explain the following code";
            case "refactor" -> "Please refactor and improve the following code";
            case "tests"    -> "Please generate comprehensive unit tests for the following code";
            default         -> "Please debug the following code and fix any issues";
        };

        prompt.append(action).append(".\n\n");
        prompt.append("**Language:** ").append(language).append("\n");

        if (explainLevel != null && !explainLevel.equals("intermediate")) {
            prompt.append("**Explanation Level:** ").append(explainLevel).append("\n");
        }

        // Include uploaded file names for context
        if (fileNames != null && !fileNames.isEmpty()) {
            prompt.append("**Uploaded Files:** ").append(String.join(", ", fileNames)).append("\n");
        }

        prompt.append("\n");

        // Include error message if provided
        if (errorMessage != null && !errorMessage.isBlank()) {
            prompt.append("**Error / Stack Trace:**\n```\n").append(errorMessage).append("\n```\n\n");
        }

        // Include code if provided
        if (code != null && !code.isBlank()) {
            // Truncate very large code blocks to avoid token limits
            String truncatedCode = code.length() > 8000
                ? code.substring(0, 8000) + "\n... [Code truncated for analysis - showing first 8000 chars]"
                : code;

            prompt.append("**Code:**\n```").append(language).append("\n")
                  .append(truncatedCode).append("\n```\n");
        }

        return prompt.toString();
    }

    /**
     * Builds a prompt for GitHub repository analysis.
     */
    public String buildGithubPrompt(String githubUrl) {
        return """
            Please analyze the GitHub repository at: %s
            
            Provide:
            ## 📁 Project Structure
            Describe the architecture and folder organization.
            
            ## 🛠️ Tech Stack
            List all technologies, frameworks, and key dependencies detected.
            
            ## 🏗️ Architecture Analysis
            Evaluate the overall design decisions.
            
            ## 🐛 Potential Issues
            List any code smells, anti-patterns, or concerns.
            
            ## 🔒 Security Concerns
            Any obvious security issues you can identify.
            
            ## ⚡ Performance Observations
            Areas that might have performance implications.
            
            ## 💡 Improvement Suggestions
            Top 5 actionable improvements for the codebase.
            
            Note: Since you cannot actually access GitHub, base your analysis on the URL
            and ask the user to paste specific files or describe the structure for deeper analysis.
            CONFIDENCE: 50
            """.formatted(githubUrl);
    }

    /**
     * Builds a follow-up chat message prompt.
     */
    public String buildFollowUpPrompt(String userMessage) {
        return "Follow-up question about the code we were just discussing:\n\n" + userMessage;
    }
}

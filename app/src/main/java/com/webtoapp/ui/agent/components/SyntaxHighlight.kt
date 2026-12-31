package com.webtoapp.ui.agent.components

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.webtoapp.ui.theme.AppColors

object SyntaxHighlight {

    const val MAX_HIGHLIGHT_CHARS = 20_000

    fun highlight(code: String, language: String?, colors: ColorScheme? = null): AnnotatedString? {
        if (code.length > MAX_HIGHLIGHT_CHARS) return null
        val rules = rulesFor(language) ?: return null
        val styles = TokenStyles(colors)
        return buildAnnotatedString {
            code.splitToSequence("\n").forEachIndexed { index, line ->
                if (index > 0) append('\n')
                highlightLine(line, rules, styles)
            }
        }
    }

    fun supports(language: String?): Boolean = rulesFor(language) != null

    private fun AnnotatedString.Builder.highlightLine(line: String, rules: LanguageRules, styles: TokenStyles) {
        var index = 0
        while (index < line.length) {
            var best: MatchResult? = null
            var bestRule: TokenRule? = null
            for (rule in rules.tokens) {
                val m = rule.regex.find(line, index) ?: continue
                if (m.range.first == index && (best == null || m.value.length > best.value.length)) {
                    best = m
                    bestRule = rule
                }
            }
            if (best != null && bestRule != null) {
                withStyle(styles[bestRule.token]) { append(best.value) }
                index = best.range.last + 1
            } else {
                withStyle(styles.plain) { append(line[index]) }
                index++
            }
        }
    }

    private enum class Token { Keyword, StringLiteral, Comment, Number, Function }

    private class TokenStyles(colors: ColorScheme?) {
        val plain = SpanStyle(color = colors?.onSurface ?: AppColors.CodeForeground)
        private val keyword = SpanStyle(color = colors?.primary ?: AppColors.CodeKeyword, fontWeight = FontWeight.SemiBold)
        private val literal = SpanStyle(color = colors?.tertiary ?: AppColors.CodeString)
        private val comment = SpanStyle(color = colors?.onSurfaceVariant ?: AppColors.CodeComment, fontStyle = FontStyle.Italic)
        private val number = SpanStyle(color = colors?.secondary ?: AppColors.CodeNumber)
        private val function = SpanStyle(color = colors?.primary ?: AppColors.CodeFunction)

        operator fun get(token: Token) = when (token) {
            Token.Keyword -> keyword
            Token.StringLiteral -> literal
            Token.Comment -> comment
            Token.Number -> number
            Token.Function -> function
        }
    }

    private class TokenRule(val regex: Regex, val token: Token)
    private class LanguageRules(val tokens: List<TokenRule>)

    private fun rules(vararg pairs: Pair<String, Token>): LanguageRules =
        LanguageRules(pairs.map { TokenRule(Regex(it.first), it.second) })

    private fun keywords(vararg words: String): String =
        "\\b(?:${words.joinToString("|") { Regex.escape(it) }})\\b"

    private val cLikeRules = rules(
        "//[^\n]*" to Token.Comment,
        "/\\*(?:.|\\n)*?\\*/" to Token.Comment,
        "\"(?:\\\\.|[^\"\\\\\\n])*\"" to Token.StringLiteral,
        "'(?:\\\\.|[^'\\\\\\n])+'" to Token.StringLiteral,
        "`(?:\\\\.|[^`\\\\])*`" to Token.StringLiteral,
        "\\b\\d[\\d_]*(?:\\.[\\d_]+)?[fLdD]?\\b" to Token.Number,
        keywords(
            "fun", "val", "var", "class", "object", "interface", "return", "if", "else",
            "when", "for", "while", "do", "try", "catch", "finally", "throw", "throws",
            "new", "this", "super", "null", "true", "false", "import", "package",
            "public", "private", "protected", "internal", "override", "suspend",
            "companion", "data", "sealed", "enum", "static", "final", "abstract",
            "void", "int", "long", "double", "float", "boolean", "char", "byte", "short",
            "extends", "implements", "instanceof", "in", "is", "as", "by", "init",
            "constructor", "get", "set", "lateinit", "const", "inline", "reified",
            "typealias", "vararg", "out", "break", "continue", "else", "super", "this"
        ) to Token.Keyword,
        "\\b[A-Za-z_][A-Za-z0-9_]*(?=\\s*\\()" to Token.Function
    )

    private val jsRules = rules(
        "//[^\n]*" to Token.Comment,
        "/\\*(?:.|\\n)*?\\*/" to Token.Comment,
        "\"(?:\\\\.|[^\"\\\\\\n])*\"" to Token.StringLiteral,
        "'(?:\\\\.|[^'\\\\\\n])*'" to Token.StringLiteral,
        "`(?:\\\\.|[^`\\\\])*`" to Token.StringLiteral,
        "\\b\\d[\\d_]*(?:\\.[\\d_]+)?\\b" to Token.Number,
        keywords(
            "function", "const", "let", "var", "return", "if", "else", "for", "while",
            "do", "switch", "case", "default", "break", "continue", "try", "catch",
            "finally", "throw", "new", "delete", "typeof", "instanceof", "in", "of",
            "class", "extends", "super", "this", "import", "export", "from", "async",
            "await", "yield", "null", "undefined", "true", "false", "void", "static", "get", "set"
        ) to Token.Keyword,
        "\\b[A-Za-z_$][A-Za-z0-9_$]*(?=\\s*\\()" to Token.Function
    )

    private val pythonRules = rules(
        "#[^\n]*" to Token.Comment,
        "\"\"\"(?:.|\\n)*?\"\"\"" to Token.StringLiteral,
        "'''(?:.|\\n)*?'''" to Token.StringLiteral,
        "\"(?:\\\\.|[^\"\\\\\\n])*\"" to Token.StringLiteral,
        "'(?:\\\\.|[^'\\\\\\n])*'" to Token.StringLiteral,
        "\\b\\d[\\d_]*(?:\\.[\\d_]+)?\\b" to Token.Number,
        keywords(
            "def", "class", "return", "if", "elif", "else", "for", "while", "try",
            "except", "finally", "raise", "import", "from", "as", "pass", "break",
            "continue", "with", "lambda", "yield", "global", "nonlocal", "assert",
            "del", "in", "is", "not", "and", "or", "None", "True", "False", "async", "await", "print"
        ) to Token.Keyword,
        "\\b[A-Za-z_][A-Za-z0-9_]*(?=\\s*\\()" to Token.Function
    )

    private val jsonRules = rules(
        "\"(?:\\\\.|[^\"\\\\\\n])*\"(?=\\s*:)" to Token.Keyword,
        "\"(?:\\\\.|[^\"\\\\\\n])*\"" to Token.StringLiteral,
        "-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b" to Token.Number,
        "\\b(?:true|false|null)\\b" to Token.Keyword
    )

    private val markupRules = rules(
        "<!--(?:.|\\n)*?-->" to Token.Comment,
        "</?[A-Za-z][A-Za-z0-9-]*" to Token.Keyword,
        "/?>" to Token.Keyword,
        "\\b[A-Za-z-]+(?==)" to Token.Function,
        "\"(?:\\\\.|[^\"\\\\\\n])*\"" to Token.StringLiteral,
        "'(?:\\\\.|[^'\\\\\\n])*'" to Token.StringLiteral
    )

    private val bashRules = rules(
        "#[^\n]*" to Token.Comment,
        "\"(?:\\\\.|[^\"\\\\\\n])*\"" to Token.StringLiteral,
        "'(?:\\\\.|[^'\\\\\\n])*'" to Token.StringLiteral,
        "\\$\\{?[A-Za-z_][A-Za-z0-9_]*\\}?" to Token.Number,
        keywords(
            "if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done",
            "case", "esac", "in", "function", "return", "local", "export", "echo",
            "cd", "ls", "mkdir", "rm", "cp", "mv", "cat", "grep", "sed", "awk",
            "chmod", "chown", "sudo", "curl", "wget", "tar", "unzip", "source", "set", "exit"
        ) to Token.Keyword
    )

    private val cssRules = rules(
        "/\\*(?:.|\\n)*?\\*/" to Token.Comment,
        "\"(?:\\\\.|[^\"\\\\\\n])*\"" to Token.StringLiteral,
        "'(?:\\\\.|[^'\\\\\\n])*'" to Token.StringLiteral,
        "[.#]?[A-Za-z-][A-Za-z0-9-]*(?=\\s*[{,])" to Token.Function,
        "\\b\\d+(?:\\.\\d+)?(?:px|em|rem|%|vh|vw|s|ms|deg|fr)?\\b" to Token.Number,
        "\\b[a-zA-Z-]+(?=\\s*:)" to Token.Keyword
    )

    private val sqlRules = rules(
        "--[^\n]*" to Token.Comment,
        "'(?:''|[^'\\n])*'" to Token.StringLiteral,
        "\\b\\d+(?:\\.\\d+)?\\b" to Token.Number,
        Regex("select|insert|update|delete|from|where|join|left|right|inner|outer|on|group|order|by|having|limit|offset|create|table|alter|drop|index|values|set|into|and|or|not|null|primary|key|foreign|references|unique|default|as|distinct|union|all|exists|like|in|between|is", RegexOption.IGNORE_CASE).pattern to Token.Keyword
    )

    private fun rulesFor(language: String?): LanguageRules? {
        return when (language?.trim()?.lowercase()) {
            "kotlin", "kt", "kts", "java", "scala", "c", "cpp", "c++", "cs", "csharp",
            "go", "rust", "swift", "dart", "groovy" -> cLikeRules
            "js", "jsx", "javascript", "ts", "tsx", "typescript", "vue", "node" -> jsRules
            "py", "python", "python3" -> pythonRules
            "json", "jsonc" -> jsonRules
            "html", "xml", "xhtml", "svg", "vue-html", "md-html" -> markupRules
            "sh", "bash", "zsh", "shell", "console", "terminal" -> bashRules
            "css", "scss", "sass", "less" -> cssRules
            "sql", "sqlite", "mysql", "postgres", "postgresql" -> sqlRules
            else -> null
        }
    }

    internal val palette: Map<String, Color>
        get() = mapOf(
            "keyword" to AppColors.CodeKeyword,
            "string" to AppColors.CodeString,
            "comment" to AppColors.CodeComment,
            "number" to AppColors.CodeNumber,
            "function" to AppColors.CodeFunction
        )
}

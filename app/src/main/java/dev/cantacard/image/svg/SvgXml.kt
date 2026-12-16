package dev.cantacard.image.svg

/**
 * Lettore XML minimo per i loghi SVG: solo elementi, attributi e testo. Scritto a mano, senza
 * il parser XML del sistema, perché il file arriva da internet: qui le entità definite nel file
 * (`<!ENTITY>`) non si espandono mai e non si legge mai niente fuori dal testo ricevuto, così un
 * file fatto apposta non può far crescere la memoria a dismisura né far leggere altri file.
 * Commenti, istruzioni `<?...?>` e `<!DOCTYPE>` si saltano. Ogni errore dà `null`.
 */
internal object SvgXml {

    const val MAX_ELEMENTS = 10_000
    const val MAX_DEPTH = 48

    class Element(val name: String, val attrs: Map<String, String>) {
        val children = ArrayList<Element>()
        val text = StringBuilder()
    }

    private class Limit : RuntimeException()

    /** La radice del documento, o `null` se il testo non è XML leggibile o supera i limiti. */
    fun parse(xml: String): Element? = try {
        Reader(xml).document()
    } catch (e: Limit) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    }

    private class Reader(private val s: String) {
        private var i = 0
        private var count = 0

        fun document(): Element? {
            var root: Element? = null
            val stack = ArrayList<Element>()
            while (i < s.length) {
                val lt = s.indexOf('<', i)
                if (lt < 0) break
                if (lt > i) stack.lastOrNull()?.text?.append(decode(s.substring(i, lt)))
                i = lt
                when {
                    s.startsWith("<!--", i) -> i = after("-->", i + 4) ?: return null
                    s.startsWith("<![CDATA[", i) -> {
                        val end = s.indexOf("]]>", i + 9).takeIf { it >= 0 } ?: return null
                        stack.lastOrNull()?.text?.append(s, i + 9, end)
                        i = end + 3
                    }
                    s.startsWith("<?", i) -> i = after("?>", i + 2) ?: return null
                    s.startsWith("<!", i) -> i = skipDeclaration(i + 2) ?: return null
                    s.startsWith("</", i) -> {
                        val gt = s.indexOf('>', i).takeIf { it >= 0 } ?: return null
                        val name = localName(s.substring(i + 2, gt).trim())
                        i = gt + 1
                        // Chiude l'elemento aperto con quel nome (tollerante: un tag in più si ignora).
                        val at = stack.indexOfLast { it.name == name }
                        if (at >= 0) while (stack.size > at) stack.removeAt(stack.size - 1)
                        if (stack.isEmpty() && root != null) return root
                    }
                    else -> {
                        val (element, selfClosing) = startTag() ?: return null
                        if (++count > MAX_ELEMENTS) throw Limit()
                        val parent = stack.lastOrNull()
                        if (parent == null) {
                            if (root != null) return root
                            root = element
                        } else {
                            parent.children.add(element)
                        }
                        if (!selfClosing) {
                            stack.add(element)
                            if (stack.size > MAX_DEPTH) throw Limit()
                        } else if (parent == null) {
                            return root
                        }
                    }
                }
            }
            // Un file troncato: si tiene quello che è arrivato (i loghi scaricati a metà non si
            // vedono comunque, perché il download si scarta prima).
            return root
        }

        private fun after(token: String, from: Int): Int? = s.indexOf(token, from).takeIf { it >= 0 }?.plus(token.length)

        /** `<!DOCTYPE ...>` con l'eventuale parte tra parentesi quadre: saltato, mai interpretato. */
        private fun skipDeclaration(from: Int): Int? {
            var j = from
            var depth = 0
            while (j < s.length) {
                when (s[j]) {
                    '[' -> depth++
                    ']' -> depth--
                    '>' -> if (depth <= 0) return j + 1
                }
                j++
            }
            return null
        }

        private fun startTag(): Pair<Element, Boolean>? {
            i++ // '<'
            val nameStart = i
            while (i < s.length && !s[i].isWhitespace() && s[i] != '>' && s[i] != '/') i++
            val name = localName(s.substring(nameStart, i))
            if (name.isEmpty()) return null
            val attrs = HashMap<String, String>()
            while (true) {
                while (i < s.length && s[i].isWhitespace()) i++
                if (i >= s.length) return null
                when (s[i]) {
                    '>' -> {
                        i++
                        return Element(name, attrs) to false
                    }
                    '/' -> {
                        i = after(">", i) ?: return null
                        return Element(name, attrs) to true
                    }
                }
                val keyStart = i
                while (i < s.length && s[i] != '=' && !s[i].isWhitespace() && s[i] != '>' && s[i] != '/') i++
                val key = s.substring(keyStart, i)
                while (i < s.length && s[i].isWhitespace()) i++
                if (i < s.length && s[i] == '=') {
                    i++
                    while (i < s.length && s[i].isWhitespace()) i++
                    if (i >= s.length) return null
                    val quote = s[i]
                    if (quote == '"' || quote == '\'') {
                        val end = s.indexOf(quote, i + 1).takeIf { it >= 0 } ?: return null
                        attrs[key] = decode(s.substring(i + 1, end))
                        i = end + 1
                    } else {
                        val start = i
                        while (i < s.length && !s[i].isWhitespace() && s[i] != '>') i++
                        attrs[key] = decode(s.substring(start, i))
                    }
                } else if (key.isEmpty()) {
                    i++ // carattere non valido: si salta
                }
            }
        }
    }

    /** "svg:path" → "path": i loghi esportati a volte ripetono il prefisso dello spazio dei nomi. */
    private fun localName(name: String): String = name.substringAfter(':')

    /** Solo le entità predefinite e i riferimenti numerici; le altre restano come sono. */
    fun decode(text: String): String {
        if ('&' !in text) return text
        val out = StringBuilder(text.length)
        var j = 0
        while (j < text.length) {
            val c = text[j]
            val semi = if (c == '&') text.indexOf(';', j) else -1
            if (semi < 0 || semi - j > 10) {
                out.append(c)
                j++
                continue
            }
            val entity = text.substring(j + 1, semi)
            val decoded: String? = when {
                entity == "amp" -> "&"
                entity == "lt" -> "<"
                entity == "gt" -> ">"
                entity == "quot" -> "\""
                entity == "apos" -> "'"
                entity.startsWith("#x") || entity.startsWith("#X") -> entity.substring(2).toIntOrNull(16)?.let(::codePoint)
                entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let(::codePoint)
                else -> null
            }
            if (decoded == null) {
                out.append(c)
                j++
            } else {
                out.append(decoded)
                j = semi + 1
            }
        }
        return out.toString()
    }

    private fun codePoint(cp: Int): String? =
        if (cp in 1..0x10FFFF && cp !in 0xD800..0xDFFF) String(Character.toChars(cp)) else null
}

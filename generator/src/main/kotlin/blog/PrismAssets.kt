package blog

import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.readText

/**
 * Copies Prism.js from the `prismjs` npm package into the output assets:
 * the core, the autoloader, and the grammars of the languages the articles
 * actually use (plus the grammars those depend on).
 *
 * The minified files carry no license notice; `articles/licenses.md` holds
 * Prism's MIT license text instead.
 */
object PrismAssets {
  const val SCRIPTS_HTML =
    """<script src="/assets/prism-core.min.js" defer></script>
    <script src="/assets/prism-autoloader.min.js" data-autoloader-path="/assets/" defer></script>"""

  private val LANGUAGE_CLASS_REGEX = Regex("""<code class="language-([^"\s]+)""")

  /** Languages of the fenced code blocks in rendered article HTML, lowercased as Prism does. */
  fun languagesIn(html: String): Set<String> =
    LANGUAGE_CLASS_REGEX
      .findAll(html)
      .map { it.groupValues[1].lowercase() }
      .toSet()

  /** Returns the number of files copied. Languages Prism does not know are reported and skipped. */
  fun sync(
    prismDir: Path,
    assetsDir: Path,
    languages: Set<String>,
  ): Int {
    if (languages.isEmpty()) return 0
    check(prismDir.isDirectory()) {
      "$prismDir not found. Run `npm ci` before generating: Prism.js is installed from npm."
    }

    val components = Components.load(prismDir.resolve("components.json"))
    val grammars = linkedSetOf<String>()
    for (language in languages) {
      val id = components.resolve(language)
      if (id == null) {
        println("Prism has no grammar for '$language'; its code blocks stay unhighlighted")
        continue
      }
      components.collectWithRequirements(id, grammars)
    }
    if (grammars.isEmpty()) return 0

    val files =
      mapOf(
        "components/prism-core.min.js" to "prism-core.min.js",
        "plugins/autoloader/prism-autoloader.min.js" to "prism-autoloader.min.js",
      ) + grammars.associate { "components/prism-$it.min.js" to "prism-$it.min.js" }

    return files.count { (relativePath, targetName) ->
      val source = prismDir.resolve(relativePath)
      check(source.exists()) { "$source is missing from the prismjs package" }
      StaticFileSyncer.copyIfStale(source, assetsDir.resolve(targetName))
    }
  }

  private class Components(
    private val requirements: Map<String, List<String>>,
    private val aliases: Map<String, String>,
  ) {
    fun resolve(language: String): String? = if (language in requirements) language else aliases[language]

    fun collectWithRequirements(
      id: String,
      into: MutableSet<String>,
    ) {
      if (!into.add(id)) return
      requirements[id].orEmpty().forEach { collectWithRequirements(it, into) }
    }

    companion object {
      // components.json is plain JSON, which the YAML loader already on the classpath reads.
      fun load(path: Path): Components {
        val root = Load(LoadSettings.builder().build()).loadFromString(path.readText()) as Map<*, *>
        val languages = root["languages"] as Map<*, *>
        val requirements = mutableMapOf<String, List<String>>()
        val aliases = mutableMapOf<String, String>()
        for ((key, value) in languages) {
          val id = key.toString()
          if (id == "meta" || value !is Map<*, *>) continue
          requirements[id] = stringList(value["require"])
          stringList(value["alias"]).forEach { aliases[it] = id }
        }
        return Components(requirements, aliases)
      }

      private fun stringList(value: Any?): List<String> =
        when (value) {
          is String -> listOf(value)
          is List<*> -> value.map { it.toString() }
          else -> emptyList()
        }
    }
  }
}

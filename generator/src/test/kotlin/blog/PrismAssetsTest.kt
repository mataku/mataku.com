package blog

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrismAssetsTest {
  @TempDir
  lateinit var root: Path

  private val prismDir: Path get() = root.resolve("node_modules/prismjs")
  private val assetsDir: Path get() = root.resolve("output/assets")

  private fun installPrism(vararg grammars: String) {
    val files =
      listOf("components/prism-core.min.js", "plugins/autoloader/prism-autoloader.min.js") +
        grammars.map { "components/prism-$it.min.js" }
    for (file in files) {
      val path = prismDir.resolve(file)
      path.parent.createDirectories()
      path.writeText("// $file")
    }
    prismDir.resolve("components.json").writeText(
      """
      {
        "languages": {
          "meta": { "path": "components/prism-{id}" },
          "markup": { "title": "Markup", "alias": ["html", "xml"] },
          "clike": { "title": "C-like" },
          "kotlin": { "title": "Kotlin", "require": "clike", "alias": ["kt", "kts"] },
          "docker": { "title": "Docker", "alias": "dockerfile" },
          "json": { "title": "JSON" },
          "json5": { "title": "JSON5", "require": "json" },
          "erb": { "title": "ERB", "require": ["kotlin", "markup"] }
        }
      }
      """.trimIndent(),
    )
  }

  private fun copiedFiles(): Set<String> = if (assetsDir.exists()) assetsDir.listDirectoryEntries().map { it.name }.toSet() else emptySet()

  @Test
  fun `collects lowercased languages from fenced code blocks`() {
    val html =
      """
      <pre><code class="language-kotlin">val a = 1</code></pre>
      <pre><code class="language-Dockerfile">FROM scratch</code></pre>
      <pre><code class="language-kotlin">val b = 2</code></pre>
      <pre><code>plain</code></pre>
      <p><code>inline</code></p>
      """.trimIndent()

    assertEquals(setOf("kotlin", "dockerfile"), PrismAssets.languagesIn(html))
  }

  @Test
  fun `copies core, autoloader and grammars with their requirements`() {
    installPrism("markup", "clike", "kotlin", "docker", "json", "json5", "erb")

    val copied = PrismAssets.sync(prismDir, assetsDir, setOf("kotlin"))

    assertEquals(4, copied)
    assertEquals(
      setOf(
        "prism-core.min.js",
        "prism-autoloader.min.js",
        "prism-kotlin.min.js",
        "prism-clike.min.js",
      ),
      copiedFiles(),
    )
  }

  @Test
  fun `resolves aliases and transitive requirements`() {
    installPrism("markup", "clike", "kotlin", "docker", "json", "json5", "erb")

    PrismAssets.sync(prismDir, assetsDir, setOf("dockerfile", "xml", "erb"))

    assertEquals(
      setOf(
        "prism-core.min.js",
        "prism-autoloader.min.js",
        "prism-docker.min.js",
        "prism-markup.min.js",
        "prism-erb.min.js",
        "prism-kotlin.min.js",
        "prism-clike.min.js",
      ),
      copiedFiles(),
    )
  }

  @Test
  fun `skips languages Prism does not know`() {
    installPrism("markup", "clike", "kotlin", "docker", "json", "json5", "erb")

    val copied = PrismAssets.sync(prismDir, assetsDir, setOf("nosuchlang"))

    assertEquals(0, copied)
    assertTrue(copiedFiles().isEmpty())
  }

  @Test
  fun `does not copy again when assets are up to date`() {
    installPrism("markup", "clike", "kotlin", "docker", "json", "json5", "erb")
    PrismAssets.sync(prismDir, assetsDir, setOf("json5"))

    assertEquals(0, PrismAssets.sync(prismDir, assetsDir, setOf("json5")))
  }

  @Test
  fun `does nothing without languages even when prismjs is not installed`() {
    assertEquals(0, PrismAssets.sync(prismDir, assetsDir, emptySet()))
    assertFalse(assetsDir.exists())
  }

  @Test
  fun `fails with the fix when prismjs is not installed`() {
    val error = assertFailsWith<IllegalStateException> { PrismAssets.sync(prismDir, assetsDir, setOf("kotlin")) }

    assertTrue(error.message!!.contains("npm ci"))
  }
}

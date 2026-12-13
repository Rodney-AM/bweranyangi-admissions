package ug.bweranyangi.portal

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.ComposeViewport
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.browser.document
import org.jetbrains.skia.Image
import ug.bweranyangi.shared.api.PickedFile
import ug.bweranyangi.shared.validation.SimpleDate

// ---------------------------------------------------------------------------
// Small browser helpers (JavaScript), called from Kotlin/Wasm via js("…")
// ---------------------------------------------------------------------------
private fun jsOrigin(): String = js("window.location.origin")

private fun jsHash(): String = js("window.location.hash")

private fun jsSetHash(hash: String) {
    js("if (window.location.hash !== hash) { window.location.hash = hash; } window.scrollTo(0, 0);")
}

private fun jsOnHashChange(callback: (String) -> Unit) {
    js("window.addEventListener('hashchange', () => callback(window.location.hash));")
}

private fun jsNavigate(url: String) {
    js("window.location.href = url;")
}

private fun jsOpenTab(url: String) {
    js("window.open(url, '_blank', 'noopener');")
}

/** Ctrl+K / Cmd+K anywhere on the page (the page itself may hold the keyboard rather than the app) */
private fun jsOnFindKey(callback: () -> Unit) {
    js("""
        document.addEventListener('keydown', (e) => {
            if ((e.ctrlKey || e.metaKey) && (e.key === 'k' || e.key === 'K')) { e.preventDefault(); callback(); }
        }, true);
    """)
}

private fun jsStorageGet(key: String): String? = js("(() => { try { return window.localStorage.getItem(key); } catch (e) { return null; } })()")

private fun jsStorageSet(key: String, value: String?) {
    js("try { if (value == null) { window.localStorage.removeItem(key); } else { window.localStorage.setItem(key, value); } } catch (e) {}")
}

private fun jsSessionGet(key: String): String? = js("(() => { try { return window.sessionStorage.getItem(key); } catch (e) { return null; } })()")

private fun jsSessionSet(key: String, value: String?) {
    js("try { if (value == null) { window.sessionStorage.removeItem(key); } else { window.sessionStorage.setItem(key, value); } } catch (e) {}")
}

private fun jsToday(): String =
    js("(() => { const d = new Date(); return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0'); })()")

private fun jsPickFile(accept: String, callback: (String, String, String) -> Unit) {
    js("""
        const input = document.createElement('input');
        input.type = 'file';
        input.accept = accept;
        input.onchange = () => {
            const f = input.files && input.files[0];
            if (!f) return;
            const reader = new FileReader();
            reader.onload = () => callback(f.name, f.type || 'application/octet-stream', String(reader.result));
            reader.readAsDataURL(f);
        };
        input.click();
    """)
}

class WebPlatform : PortalPlatform {
    override val apiBaseUrl: String = jsOrigin()

    override fun today(): SimpleDate = SimpleDate.parse(jsToday()) ?: SimpleDate(2026, 1, 1)

    override fun openUrl(url: String) = jsNavigate(url)

    override fun openInNewTab(url: String) = jsOpenTab(url)

    override fun storageGet(key: String): String? = jsStorageGet(key)

    override fun storageSet(key: String, value: String?) = jsStorageSet(key, value)

    override fun sessionGet(key: String): String? = jsSessionGet(key)

    override fun sessionSet(key: String, value: String?) = jsSessionSet(key, value)

    @OptIn(ExperimentalEncodingApi::class)
    override fun pickDocument(accept: String, onPicked: (PickedFile) -> Unit) {
        jsPickFile(accept) { name, type, dataUrl ->
            val base64 = dataUrl.substringAfter("base64,", "")
            val bytes = runCatching { Base64.decode(base64) }.getOrNull() ?: return@jsPickFile
            onPicked(PickedFile(name, type, bytes))
        }
    }

    override fun decodeImage(bytes: ByteArray): ImageBitmap? =
        runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

    override fun currentRoute(): String = jsHash().removePrefix("#").ifEmpty { "/apply" }

    override fun setRoute(route: String) = jsSetHash("#$route")

    override fun onRouteChanged(listener: (String) -> Unit) = jsOnHashChange { listener(it.removePrefix("#")) }
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    // "Find a screen" in the staff portal
    jsOnFindKey { if (AppSignals.staffShell) AppSignals.openFinder++ }
    ComposeViewport(document.body!!) {
        PortalApp(WebPlatform())
    }
}

@file:OptIn(ExperimentalWasmJsInterop::class)

package com.salud360.core.data.files

import kotlinx.coroutines.await
import kotlin.io.encoding.Base64
import kotlin.js.Promise

/**
 * Web: los adjuntos se guardan en IndexedDB del navegador (base `salud360-adjuntos`, almacén `archivos`), así sobreviven a la recarga
 * de la pestaña como en Android e iOS sobreviven en disco (spec 101, Q1, RF-7). Antes vivían en memoria de la pestaña: las rutas `mem:`
 * que hayan quedado anotadas en la base ya no tienen archivo (se perdieron al recargar, como antes) y se leen como inexistentes.
 *
 * Si el navegador rechaza la escritura (cuota llena, modo privado sin IndexedDB), [guardar] lanza la excepción, como lo hace el disco en
 * las otras plataformas. Se usa `js()` como el resto del código web de `core:data` (`kotlinx.browser` no está en su classpath); los bytes
 * cruzan a JS en Base64 y se guardan como `Uint8Array`.
 */
actual class ArchivoStore {
    actual suspend fun guardar(id: String, nombre: String, bytes: ByteArray): String {
        val clave = "$PREFIJO$id.${extensionDe(nombre).ifEmpty { "bin" }}"
        idbGuardar(clave, Base64.encode(bytes)).await<JsAny?>()
        return clave
    }

    actual suspend fun leer(ruta: String): ByteArray? {
        if (!ruta.startsWith(PREFIJO)) return null
        val base64 = idbLeer(ruta).await<JsAny?>() as? JsString ?: return null
        return Base64.decode(base64.toString())
    }

    actual suspend fun existe(ruta: String): Boolean =
        ruta.startsWith(PREFIJO) && (idbExiste(ruta).await<JsAny?>() as? JsBoolean)?.toBoolean() == true

    actual suspend fun borrar(ruta: String) {
        if (ruta.startsWith(PREFIJO)) idbBorrar(ruta).await<JsAny?>()
    }

    private companion object {
        const val PREFIJO = "idb:"
    }
}

// Cada función abre (una sola vez por pestaña, guardada en `globalThis.__s360adjuntos`) la base y hace una transacción. Si abrir falla,
// se olvida la promesa para reintentar la próxima vez. Los errores de la transacción (p. ej. `QuotaExceededError`) rechazan la promesa.

private fun idbGuardar(clave: String, base64: String): Promise<JsAny?> = js(
    """(async () => {
        const abrir = () => globalThis.__s360adjuntos || (globalThis.__s360adjuntos = new Promise((ok, mal) => {
            const r = indexedDB.open('salud360-adjuntos', 1);
            r.onupgradeneeded = () => r.result.createObjectStore('archivos');
            r.onsuccess = () => ok(r.result);
            r.onerror = () => mal(r.error);
        }).catch((e) => { globalThis.__s360adjuntos = null; throw e; }));
        const db = await abrir();
        const bin = atob(base64);
        const bytes = new Uint8Array(bin.length);
        for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
        await new Promise((ok, mal) => {
            const tx = db.transaction('archivos', 'readwrite');
            tx.objectStore('archivos').put(bytes, clave);
            tx.oncomplete = () => ok(null);
            tx.onerror = () => mal(tx.error);
            tx.onabort = () => mal(tx.error || new Error('escritura cancelada'));
        });
        return null;
    })()"""
)

private fun idbLeer(clave: String): Promise<JsAny?> = js(
    """(async () => {
        const abrir = () => globalThis.__s360adjuntos || (globalThis.__s360adjuntos = new Promise((ok, mal) => {
            const r = indexedDB.open('salud360-adjuntos', 1);
            r.onupgradeneeded = () => r.result.createObjectStore('archivos');
            r.onsuccess = () => ok(r.result);
            r.onerror = () => mal(r.error);
        }).catch((e) => { globalThis.__s360adjuntos = null; throw e; }));
        const db = await abrir();
        const bytes = await new Promise((ok, mal) => {
            const r = db.transaction('archivos', 'readonly').objectStore('archivos').get(clave);
            r.onsuccess = () => ok(r.result);
            r.onerror = () => mal(r.error);
        });
        if (!bytes) return null;
        let bin = '';
        for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
        return btoa(bin);
    })()"""
)

private fun idbExiste(clave: String): Promise<JsAny?> = js(
    """(async () => {
        const abrir = () => globalThis.__s360adjuntos || (globalThis.__s360adjuntos = new Promise((ok, mal) => {
            const r = indexedDB.open('salud360-adjuntos', 1);
            r.onupgradeneeded = () => r.result.createObjectStore('archivos');
            r.onsuccess = () => ok(r.result);
            r.onerror = () => mal(r.error);
        }).catch((e) => { globalThis.__s360adjuntos = null; throw e; }));
        const db = await abrir();
        return await new Promise((ok, mal) => {
            const r = db.transaction('archivos', 'readonly').objectStore('archivos').count(clave);
            r.onsuccess = () => ok(r.result > 0);
            r.onerror = () => mal(r.error);
        });
    })()"""
)

private fun idbBorrar(clave: String): Promise<JsAny?> = js(
    """(async () => {
        const abrir = () => globalThis.__s360adjuntos || (globalThis.__s360adjuntos = new Promise((ok, mal) => {
            const r = indexedDB.open('salud360-adjuntos', 1);
            r.onupgradeneeded = () => r.result.createObjectStore('archivos');
            r.onsuccess = () => ok(r.result);
            r.onerror = () => mal(r.error);
        }).catch((e) => { globalThis.__s360adjuntos = null; throw e; }));
        const db = await abrir();
        await new Promise((ok, mal) => {
            const tx = db.transaction('archivos', 'readwrite');
            tx.objectStore('archivos').delete(clave);
            tx.oncomplete = () => ok(null);
            tx.onerror = () => mal(tx.error);
            tx.onabort = () => mal(tx.error || new Error('borrado cancelado'));
        });
        return null;
    })()"""
)

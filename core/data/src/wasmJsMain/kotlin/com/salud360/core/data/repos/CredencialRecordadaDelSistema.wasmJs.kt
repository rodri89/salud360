package com.salud360.core.data.repos

import eu.anifantakis.lib.ksafe.KSafe
import eu.anifantakis.lib.ksafe.awaitCacheReady

/**
 * Web: KSafe cifra con una clave WebCrypto no exportable (en IndexedDB) y guarda en `localStorage`. Los valores se descifran en
 * segundo plano al crearlo: antes de leer hay que esperar `awaitCacheReady`.
 */
fun CredencialRecordadaDelSistema(): CredencialRecordada =
    CredencialRecordadaKSafe(KSafe(CredencialRecordadaKSafe.ARCHIVO)) { awaitCacheReady() }

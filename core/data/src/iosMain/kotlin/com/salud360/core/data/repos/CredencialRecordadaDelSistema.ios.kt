package com.salud360.core.data.repos

import eu.anifantakis.lib.ksafe.KSafe

/** iOS: KSafe con la clave en el Keychain. */
fun CredencialRecordadaDelSistema(): CredencialRecordada = CredencialRecordadaKSafe(KSafe(CredencialRecordadaKSafe.ARCHIVO))

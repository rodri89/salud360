package com.salud360.core.data.repos

import android.content.Context
import eu.anifantakis.lib.ksafe.KSafe

/** Android: KSafe con la clave en el Android Keystore. */
fun CredencialRecordadaDelSistema(context: Context): CredencialRecordada =
    CredencialRecordadaKSafe(KSafe(context.applicationContext, CredencialRecordadaKSafe.ARCHIVO))

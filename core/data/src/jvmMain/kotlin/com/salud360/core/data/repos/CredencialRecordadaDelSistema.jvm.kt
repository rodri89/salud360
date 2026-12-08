package com.salud360.core.data.repos

import eu.anifantakis.lib.ksafe.KSafe
import java.io.File

/** JVM (tests): KSafe en [directorio]; la clave va al llavero del sistema salvo `ksafe.jvm.keyVault=software`. */
fun CredencialRecordadaDelSistema(directorio: File? = null): CredencialRecordada =
    CredencialRecordadaKSafe(KSafe(CredencialRecordadaKSafe.ARCHIVO, baseDir = directorio))

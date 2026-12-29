plugins { id("salud360.kmp.library") }

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":core:model"))
            api(project(":core:database"))
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.serialization.json)
            api(libs.multiplatform.settings)
            api(libs.koin.core)
            // La contraseña recordada, cifrada con la clave del sistema (Keystore, Keychain, WebCrypto): `CredencialRecordadaKSafe`.
            implementation(libs.ksafe)
        }
        androidMain.dependencies { implementation(libs.ktor.client.okhttp) }
        jvmTest.dependencies { implementation(libs.sqldelight.sqlite) }
        iosMain.dependencies { implementation(libs.ktor.client.darwin) }
        jvmMain.dependencies { implementation(libs.ktor.client.cio) }
        wasmJsMain.dependencies { implementation(libs.ktor.client.js) }
    }
}

// `HcPediatriaE2ETest` corre contra una API de pediatría de verdad (el MAMP en desarrollo). Se saltea
// sola si no se le pasan estas propiedades, así el `jvmTest` de siempre sigue sin necesitar servidor.
tasks.withType<Test>().configureEach {
    // `CredencialRecordadaKSafeTest`: en la JVM KSafe guardaría la clave en el llavero del sistema; en los tests, por software.
    systemProperty("ksafe.jvm.keyVault", "software")
    listOf(
        "salud360.test.hc.pediatria", "salud360.test.hc.token", "salud360.test.hc.paciente",
        "salud360.test.hc.dni", "salud360.test.hc.nombre", "salud360.test.hc.apellido",
        "salud360.test.hc.token.admin", "salud360.test.hc.pediatria.t011", "salud360.test.hc.pediatria.t012",
        "salud360.test.hc.clinica", "salud360.test.hc.clinica.token", "salud360.test.hc.clinica.token.admin",
        "salud360.test.hc.clinica.ficha", "salud360.test.hc.clinica.ficha.ajena", "salud360.test.hc.clinica.consultas.ocultas",
        "salud360.test.hc.clinica.consulta.ajena",
        // Spec 102 (T20): `HcOdontologiaE2ETest`, solo contra la copia local de odontología.
        "salud360.test.hc.odontologia", "salud360.test.hc.odontologia.token", "salud360.test.hc.odontologia.token.admin",
        "salud360.test.hc.odontologia.dni",
        // Spec 103 (T14): `HcOdontologiaDeudoresE2ETest`.
        "salud360.test.hc.odontologia.deudores", "salud360.test.hc.odontologia.deudores.no",
        // Spec 008 (T14): `HcOdontologiaLicenciaVencidaE2ETest`.
        "salud360.test.hc.odontologia.licencia",
        // Spec 104 (T23): `HcOdontologiaEscrituraE2ETest` escribe en la web; solo con `.escritura=si` y contra la copia local.
        "salud360.test.hc.odontologia.escritura", "salud360.test.hc.odontologia.dni.nuevo", "salud360.test.hc.odontologia.dni.completar",
        // Spec 105 (T9): ortodoncia en `HcOdontologiaE2ETest` y `HcOdontologiaEscrituraE2ETest`.
        "salud360.test.hc.odontologia.dni.ortodoncia", "salud360.test.hc.odontologia.dni.sin.ortodoncia",
        // Spec 108 (A8): escritura de las cuatro secciones de ortodoncia en `HcOdontologiaEscrituraE2ETest`.
        "salud360.test.hc.odontologia.dni.ortodoncia.escritura",
        // Spec 010 (T13): `EstiloConsultorioE2ETest`, solo contra la copia local de turnos y sobre un consultorio inventado.
        "salud360.test.turnos.estilo", "salud360.test.turnos.estilo.token", "salud360.test.turnos.estilo.consultorio",
    ).forEach { clave -> providers.gradleProperty(clave).orNull?.let { systemProperty(clave, it) } }
}

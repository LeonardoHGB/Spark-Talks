package com.stalks.settings

import java.io.File

/**
 * Diretório base do STalks no perfil do usuário — equivalente ao `Spark.getSparkUserHome()` da stack
 * antiga. Guarda settings (`stalks.properties`), a chave de cifra (`security/local.key`) e os KeyStores.
 *
 * Apontar dados da stack antiga para cá (ou este método para o home do Spark) reaproveita senhas e
 * certificados já salvos — o porte do `Encryptor` mantém o mesmo formato em disco.
 */
fun stalksHome(): File = File(System.getProperty("user.home"), ".stalks")

import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.util.HexFormat

plugins {
    id("com.android.asset-pack")
}

assetPack {
    packName.set(project.name)
    dynamicDelivery { deliveryType.set("on-demand") }
}

val dataName = project.name
val staged = projectDir.resolve("src/main/assets/$dataName.bin")
val manifest = projectDir.parentFile.resolve("index/delivery.json")
val verifyPart = tasks.register("checkDeliveryPart") {
    inputs.files(staged, manifest)
    doLast {
        val index = JsonSlurper().parse(manifest) as Map<*, *>
        val entry = (index["content"] as List<*>).flatMap { (it as Map<*, *>)["parts"] as List<*> }
            .map { it as Map<*, *> }.single { it["pack"] == dataName }
        val digest = MessageDigest.getInstance("SHA-256")
        staged.inputStream().use { source ->
            val block = ByteArray(1024 * 1024)
            while (true) {
                val count = source.read(block)
                if (count < 0) break
                digest.update(block, 0, count)
            }
        }
        require(HexFormat.of().formatHex(digest.digest()) == entry["sha256"]) { "Play pack changed" }
    }
}
tasks.matching { it.name.contains("AssetPack") }.configureEach { dependsOn(verifyPart) }

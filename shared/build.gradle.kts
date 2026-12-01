plugins { kotlin("jvm"); kotlin("plugin.serialization") }
kotlin { jvmToolchain(17) }
dependencies {
  api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
  api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
  implementation("org.bouncycastle:bcpkix-jdk18on:1.78.1")
  implementation("org.jmdns:jmdns:3.5.9")
}

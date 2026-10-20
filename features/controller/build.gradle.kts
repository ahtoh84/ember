import org.gradle.api.tasks.*
import org.gradle.api.file.*

plugins { id("com.android.library") }
android {
 namespace = "dev.mokomis.oppopilot.controller"
 compileSdk = 36
 defaultConfig { minSdk = 31 }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation(project(":core")) }

abstract class BuildRumbleDaemon : DefaultTask() {
 @get:InputFile abstract val source: RegularFileProperty
 @get:InputFile abstract val compiler: RegularFileProperty
 @get:OutputDirectory abstract val outputDirectory: DirectoryProperty
 @get:javax.inject.Inject abstract val execOperations: org.gradle.process.ExecOperations
 @TaskAction fun compile() {
  val binary = outputDirectory.file("oppopilot/controller/rumblebridged").get().asFile
  binary.parentFile.mkdirs()
  execOperations.exec {
   commandLine(compiler.get().asFile.absolutePath, "-O2", "-Wall", "-Wextra", "-fPIE", "-pie", source.get().asFile.absolutePath, "-o", binary.absolutePath, "-lm", "-pthread")
  }
 }
}
val buildDaemon = tasks.register<BuildRumbleDaemon>("buildRumbleDaemon") {
 source.set(layout.projectDirectory.file("src/main/cpp/rumblebridged.c"))
 val ndk = System.getenv("ANDROID_NDK_HOME") ?: "${android.sdkDirectory}/ndk/27.0.12077973"
 val host = if (System.getProperty("os.name").contains("Mac")) "darwin-x86_64" else "linux-x86_64"
 compiler.set(file("$ndk/toolchains/llvm/prebuilt/$host/bin/aarch64-linux-android29-clang"))
 outputDirectory.set(layout.buildDirectory.dir("generated/daemonAssets"))
}
androidComponents.onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(buildDaemon, BuildRumbleDaemon::outputDirectory) }

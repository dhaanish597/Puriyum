package app.puriyum.core.speech

import app.puriyum.core.recognition.SpeakAuthorization
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier
import java.util.jar.JarFile
import javax.inject.Inject

/**
 * Verifies INV-01 at the `:core:speech` boundary: `SpeechOutput.speak` and `AndroidSpeechOutput.speak`
 * accept only [SpeakAuthorization], Hilt binds no raw speech collaborator, internal TTS/focus
 * types have no `@Inject` constructors, and no other type in `:core:speech` exposes a `speak` method.
 */
class SpeakAuthorizationContractTest {
    @Test
    fun speakAcceptsOnlySpeakAuthorization() {
        listOf(SpeechOutput::class.java, AndroidSpeechOutput::class.java).forEach { type ->
            val speakMethods = type.declaredMethods.filter { it.name == "speak" && !it.isSynthetic }
            assertThat(speakMethods).hasSize(1)
            assertThat(speakMethods.single().parameterTypes.toList())
                .containsExactly(SpeakAuthorization::class.java)
        }
    }

    @Test
    fun speechModuleBindsOnlyPublicOutputAndCaptionInterfaces() {
        val boundReturnTypes =
            SpeechModule::class.java.declaredMethods
                .filter { Modifier.isAbstract(it.modifiers) }
                .map { it.returnType }

        assertThat(boundReturnTypes).containsExactly(SpeechOutput::class.java, CaptionEngine::class.java)
    }

    @Test
    fun noOtherClassExposesSpeakMethod() {
        val internalSpeakImplementations =
            setOf(
                TtsEngine::class.java.name,
                AndroidTtsEngine::class.java.name,
                DefaultSpeechOutput::class.java.name,
            )
        val classes = discoverMainClasses()
        assertThat(classes.map { it.name })
            .containsAtLeast(SpeechOutput::class.java.name, AndroidSpeechOutput::class.java.name)

        val speakOwners =
            classes
                .filter { cls ->
                    cls.declaredMethods.any { method ->
                        Modifier.isPublic(method.modifiers) &&
                            method.name == "speak" &&
                            !method.isSynthetic
                    }
                }.map { it.name }

        assertThat(speakOwners - internalSpeakImplementations)
            .containsExactly(SpeechOutput::class.java.name, AndroidSpeechOutput::class.java.name)
    }

    @Test
    fun internalCollaboratorsAreNotHiltInjectable() {
        val internalTypes =
            listOf(
                TtsEngine::class.java,
                AndroidTtsEngine::class.java,
                AudioFocusController::class.java,
                AndroidAudioFocusController::class.java,
                DefaultSpeechOutput::class.java,
            )

        internalTypes.forEach { cls ->
            val hasInjectConstructor =
                cls.declaredConstructors.any { ctor ->
                    ctor.isAnnotationPresent(Inject::class.java)
                }
            assertThat(hasInjectConstructor).isFalse()
        }
    }

    private fun discoverMainClasses(): List<Class<*>> {
        val packagePath = "app/puriyum/core/speech"
        val loader = checkNotNull(SpeechOutput::class.java.classLoader)
        val codeSourceLocation =
            checkNotNull(
                SpeechOutput::class.java.protectionDomain
                    ?.codeSource
                    ?.location,
            )
        val locationFile = File(codeSourceLocation.path)
        val classNames = linkedSetOf<String>()
        if (locationFile.isFile && locationFile.extension == "jar") {
            collectFromJar(locationFile, packagePath, classNames)
        } else if (locationFile.isDirectory) {
            collectFromDirectory(File(locationFile, packagePath), classNames)
        }
        return classNames
            .filter { name ->
                val simple = name.substringAfterLast('.')
                !simple.contains("Test") && !simple.startsWith("Fake")
            }.map { name -> Class.forName(name, false, loader) }
    }

    private fun collectFromDirectory(
        dir: File,
        out: MutableSet<String>,
    ) {
        if (!dir.isDirectory) return
        dir
            .walkTopDown()
            .filter { it.isFile && it.extension == "class" }
            .forEach { file ->
                out.add("app.puriyum.core.speech.${file.nameWithoutExtension}")
            }
    }

    private fun collectFromJar(
        jar: File,
        packagePath: String,
        out: MutableSet<String>,
    ) {
        val prefix = "$packagePath/"
        JarFile(jar).use { jarFile ->
            jarFile
                .entries()
                .asSequence()
                .filter { !it.isDirectory && it.name.startsWith(prefix) && it.name.endsWith(".class") }
                .map { it.name.removePrefix(prefix).removeSuffix(".class") }
                .filter { '/' !in it }
                .forEach { out.add("app.puriyum.core.speech.$it") }
        }
    }
}

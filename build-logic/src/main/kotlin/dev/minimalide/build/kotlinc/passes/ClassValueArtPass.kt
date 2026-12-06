package dev.minimalide.build.kotlinc.passes

import dev.minimalide.build.kotlinc.ArtPatchPass

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.commons.ClassRemapper
import org.objectweb.asm.commons.Remapper

class ClassValueArtPass : ArtPatchPass {

    override val name: String = "class-value-shim"

    override fun handles(classFqn: String): Boolean =
        TARGETS.any { classFqn == it || classFqn.startsWith("$it\$") }

    override fun visitor(classFqn: String, next: ClassVisitor): ClassVisitor =
        ClassRemapper(next, ClassValueRemapper)

    private object ClassValueRemapper : Remapper() {
        override fun map(internalName: String): String =
            if (internalName == CLASS_VALUE) SHIM else internalName
    }

    private companion object {
        val TARGETS = setOf(
            "com.intellij.util.messages.impl.MethodHandleCache",
            "com.intellij.util.ClearableClassValue",
            "com.intellij.util.xmlb.XmlSerializerPropertyCollectorListClassValue",
            "com.intellij.serialization.PropertyCollector",
            "com.intellij.openapi.util.DefaultJDOMExternalizer",
        )
        const val CLASS_VALUE = "java/lang/ClassValue"
        const val SHIM = "dev/minimalide/compat/jdt/ClassValue"
    }
}
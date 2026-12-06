package dev.minimalide.build.kotlinc.passes

import dev.minimalide.build.kotlinc.ArtPatchPass

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class IntrospectorArtPass : ArtPatchPass {

    override val name: String = "beans-introspector"

    override fun handles(classFqn: String): Boolean = TARGETS.any { classFqn.endsWith(it) }

    override fun visitor(classFqn: String, next: ClassVisitor): ClassVisitor = Rewriter(next)

    private class Rewriter(next: ClassVisitor) : ClassVisitor(Opcodes.ASM9, next) {
        override fun visitMethod(
            access: Int,
            name: String?,
            descriptor: String?,
            signature: String?,
            exceptions: Array<out String>?,
        ): MethodVisitor {
            val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
            return object : MethodVisitor(Opcodes.ASM9, mv) {
                override fun visitMethodInsn(
                    opcode: Int,
                    owner: String,
                    methodName: String,
                    methodDescriptor: String,
                    isInterface: Boolean,
                ) {
                    if (opcode == Opcodes.INVOKESTATIC && owner == INTROSPECTOR &&
                        (methodName == "decapitalize" || methodName == "flushCaches")
                    ) {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, methodName, methodDescriptor, false)
                        return
                    }
                    super.visitMethodInsn(opcode, owner, methodName, methodDescriptor, isInterface)
                }
            }
        }
    }

    private companion object {
        const val INTROSPECTOR = "java/beans/Introspector"
        const val SHIM = "dev/minimalide/compat/jdt/IntrospectorCompat"

        val TARGETS = listOf(
            "com.intellij.openapi.util.text.StringUtil",
            "com.intellij.psi.util.PropertyUtilBase",
            "com.intellij.psi.search.searches.ExtensibleQueryFactory",
            "com.intellij.util.ref.GCUtil",
        )
    }
}
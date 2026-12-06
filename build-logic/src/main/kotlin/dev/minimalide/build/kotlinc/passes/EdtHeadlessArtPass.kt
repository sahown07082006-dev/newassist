package dev.minimalide.build.kotlinc.passes

import dev.minimalide.build.kotlinc.ArtPatchPass

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class EdtHeadlessArtPass : ArtPatchPass {

    override val name: String = "edt-headless"

    override fun handles(classFqn: String): Boolean = classFqn.endsWith("com.intellij.util.ui.EDT")

    override fun visitor(classFqn: String, next: ClassVisitor): ClassVisitor = Rewriter(next)

    private class Rewriter(next: ClassVisitor) : ClassVisitor(Opcodes.ASM9, next) {
        override fun visitMethod(
            access: Int,
            name: String?,
            descriptor: String?,
            signature: String?,
            exceptions: Array<out String>?,
        ): MethodVisitor? {
            if (name == "isCurrentThreadEdt" && descriptor == "()Z") {
                val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
                mv.visitCode()
                mv.visitInsn(Opcodes.ICONST_1)
                mv.visitInsn(Opcodes.IRETURN)
                mv.visitMaxs(1, 0)
                mv.visitEnd()
                return null
            }
            return super.visitMethod(access, name, descriptor, signature, exceptions)
        }
    }
}
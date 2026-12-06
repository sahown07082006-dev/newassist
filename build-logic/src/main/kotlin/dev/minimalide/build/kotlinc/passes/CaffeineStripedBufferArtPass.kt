package dev.minimalide.build.kotlinc

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

class CaffeineStripedBufferArtPass : ArtPatchPass {

    override val name: String = "caffeine-thread-probe"

    override fun handles(classFqn: String): Boolean = classFqn == TARGET

    override fun visitor(classFqn: String, next: ClassVisitor): ClassVisitor = Rewriter(next)

    private class Rewriter(next: ClassVisitor) : ClassVisitor(Opcodes.ASM9, next) {
        override fun visitMethod(
            access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?,
        ): MethodVisitor? {
            if (name == "getProbe" && descriptor == "()I") {
                emitDelegator(access, name, descriptor, signature, exceptions, loadArg = false)
                return null
            }
            if (name == "advanceProbe" && descriptor == "(I)I") {
                emitDelegator(access, name, descriptor, signature, exceptions, loadArg = true)
                return null
            }
            val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
            return if (name == "<clinit>") ClinitRewriter(mv) else mv
        }

        private fun emitDelegator(
            access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?,
            loadArg: Boolean,
        ) {
            val mv = cv.visitMethod(access, name, descriptor, signature, exceptions) ?: return
            mv.visitCode()
            if (loadArg) mv.visitVarInsn(Opcodes.ILOAD, 0)
            mv.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, name, descriptor, false)
            mv.visitInsn(Opcodes.IRETURN)
            mv.visitMaxs(1, if (loadArg) 1 else 0)
            mv.visitEnd()
        }
    }

    private class ClinitRewriter(next: MethodVisitor) : MethodVisitor(Opcodes.ASM9, next) {
        private var heldThreadClass = false
        private var heldProbeString = false

        private fun flush() {
            if (heldThreadClass) super.visitLdcInsn(Type.getObjectType(THREAD))
            if (heldProbeString) super.visitLdcInsn(PROBE_FIELD)
            heldThreadClass = false
            heldProbeString = false
        }

        override fun visitLdcInsn(value: Any?) {
            if (!heldThreadClass && value is Type && value.sort == Type.OBJECT && value.internalName == THREAD) {
                heldThreadClass = true
                return
            }
            if (heldThreadClass && !heldProbeString && value == PROBE_FIELD) {
                heldProbeString = true
                return
            }
            flush()
            super.visitLdcInsn(value)
        }

        override fun visitMethodInsn(
            opcode: Int, owner: String?, name: String?, descriptor: String?, isInterface: Boolean,
        ) {
            if (heldThreadClass && heldProbeString && opcode == Opcodes.INVOKESTATIC &&
                owner == UNSAFE_ACCESS && name == "objectFieldOffset" && descriptor == OFFSET_DESC
            ) {
                heldThreadClass = false
                heldProbeString = false
                super.visitInsn(Opcodes.LCONST_0)
                return
            }
            flush()
            super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)
        }

        override fun visitInsn(opcode: Int) { flush(); super.visitInsn(opcode) }
        override fun visitIntInsn(opcode: Int, operand: Int) { flush(); super.visitIntInsn(opcode, operand) }
        override fun visitVarInsn(opcode: Int, varIndex: Int) { flush(); super.visitVarInsn(opcode, varIndex) }
        override fun visitTypeInsn(opcode: Int, type: String?) { flush(); super.visitTypeInsn(opcode, type) }
        override fun visitFieldInsn(opcode: Int, owner: String?, name: String?, descriptor: String?) {
            flush(); super.visitFieldInsn(opcode, owner, name, descriptor)
        }
        override fun visitJumpInsn(opcode: Int, label: Label?) { flush(); super.visitJumpInsn(opcode, label) }
        override fun visitLabel(label: Label?) { flush(); super.visitLabel(label) }
        override fun visitLineNumber(line: Int, start: Label?) { flush(); super.visitLineNumber(line, start) }
        override fun visitFrame(type: Int, numLocal: Int, local: Array<out Any>?, numStack: Int, stack: Array<out Any>?) {
            flush(); super.visitFrame(type, numLocal, local, numStack, stack)
        }
        override fun visitMaxs(maxStack: Int, maxLocals: Int) { flush(); super.visitMaxs(maxStack, maxLocals) }
    }

    private companion object {
        const val TARGET = "com.github.benmanes.caffeine.cache.StripedBuffer"
        const val SHIM = "dev/minimalide/compat/jdt/CaffeineThreadProbe"
        const val THREAD = "java/lang/Thread"
        const val PROBE_FIELD = "threadLocalRandomProbe"
        const val UNSAFE_ACCESS = "com/github/benmanes/caffeine/cache/UnsafeAccess"
        const val OFFSET_DESC = "(Ljava/lang/Class;Ljava/lang/String;)J"
    }
}
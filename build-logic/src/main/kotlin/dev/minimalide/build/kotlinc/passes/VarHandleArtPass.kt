package dev.minimalide.build.kotlinc

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Label
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type

class VarHandleArtPass : ArtPatchPass {

    override val name: String = "var-handle-shim"

    override fun handles(classFqn: String): Boolean =
        TARGETS.any { classFqn == it || classFqn.startsWith("$it\$") }

    override fun visitor(classFqn: String, next: ClassVisitor): ClassVisitor = Rewriter(next)

    private class Rewriter(next: ClassVisitor) : ClassVisitor(Opcodes.ASM9, next) {
        override fun visitField(access: Int, name: String?, descriptor: String?, signature: String?, value: Any?) =
            super.visitField(access, name, descriptor?.let(::relocate), signature?.let(::relocate), value)

        override fun visitMethod(
            access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?,
        ): MethodVisitor = MethodRewriter(super.visitMethod(access, name, descriptor, signature, exceptions))
    }

    private class MethodRewriter(next: MethodVisitor) : MethodVisitor(Opcodes.ASM9, next) {
        override fun visitFieldInsn(opcode: Int, owner: String, name: String, descriptor: String) =
            super.visitFieldInsn(opcode, owner, name, relocate(descriptor))

        override fun visitTypeInsn(opcode: Int, type: String) =
            super.visitTypeInsn(opcode, if (type == VAR_HANDLE) SHIM else type)

        override fun visitLocalVariable(
            name: String?, descriptor: String?, signature: String?, start: Label?, end: Label?, index: Int,
        ) = super.visitLocalVariable(name, descriptor?.let(::relocate), signature?.let(::relocate), start, end, index)

        override fun visitMethodInsn(opcode: Int, owner: String, mName: String, desc: String, itf: Boolean) {
            when {
                owner == METHOD_HANDLES && mName == "lookup" ->
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "lookup", desc, false)
                owner == METHOD_HANDLES && mName == "privateLookupIn" ->
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "privateLookupIn", desc, false)
                owner == METHOD_HANDLES && mName == "arrayElementVarHandle" ->
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, "forArray", relocate(desc), false)
                owner == LOOKUP && mName == "findVarHandle" -> {
                    super.visitMethodInsn(
                        Opcodes.INVOKESTATIC, SHIM, "forField",
                        "(L$LOOKUP;${desc.substring(1).let(::relocate)}", false,
                    )
                }
                owner == VAR_HANDLE && mName in ACCESS_MODES -> {
                    super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, SHIM, mName, widen(desc), false)
                    if (mName == "getVolatile") {
                        val ret = Type.getReturnType(desc)
                        if (ret.sort == Type.OBJECT && ret.internalName != OBJECT.internalName)
                            super.visitTypeInsn(Opcodes.CHECKCAST, ret.internalName)
                    }
                }
                else -> super.visitMethodInsn(opcode, owner, mName, desc, itf)
            }
        }
    }

    private companion object {
        val TARGETS = setOf(
            "com.intellij.util.concurrency.AtomicFieldUpdater",
            "com.intellij.util.containers.ConcurrentBitSetImpl",
            "com.intellij.concurrency.ConcurrentHashMap",
            "com.intellij.concurrency.ConcurrentIntObjectHashMap",
            "com.intellij.concurrency.ConcurrentLongObjectHashMap",
        )
        val ACCESS_MODES = setOf("compareAndSet", "getVolatile", "setVolatile")
        const val VAR_HANDLE = "java/lang/invoke/VarHandle"
        const val METHOD_HANDLES = "java/lang/invoke/MethodHandles"
        const val LOOKUP = "java/lang/invoke/MethodHandles\$Lookup"
        const val SHIM = "dev/minimalide/compat/jdt/VarHandleCompat"

        val OBJECT: Type = Type.getObjectType("java/lang/Object")
        val OBJECT_ARRAY: Type = Type.getType("[Ljava/lang/Object;")

        fun relocate(descriptor: String): String = descriptor.replace("L$VAR_HANDLE;", "L$SHIM;")

        fun widen(desc: String): String =
            Type.getMethodDescriptor(
                widenType(Type.getReturnType(desc)),
                *Type.getArgumentTypes(desc).map(::widenType).toTypedArray(),
            )

        fun widenType(t: Type): Type = when {
            t.sort == Type.OBJECT -> OBJECT
            t.sort == Type.ARRAY && t.dimensions == 1 && t.elementType.sort == Type.OBJECT -> OBJECT_ARRAY
            else -> t
        }
    }
}
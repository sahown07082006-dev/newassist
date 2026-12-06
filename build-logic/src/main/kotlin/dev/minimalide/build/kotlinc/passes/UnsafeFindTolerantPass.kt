package dev.minimalide.build.kotlinc

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.InsnNode
import org.objectweb.asm.tree.LabelNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.TryCatchBlockNode
import org.objectweb.asm.tree.VarInsnNode

class UnsafeFindTolerantPass : ArtPatchPass {

    override val name: String = "unsafe-find-tolerant"

    override fun handles(classFqn: String): Boolean = classFqn == TARGET

    override fun visitor(classFqn: String, next: ClassVisitor): ClassVisitor = FindWrappingNode(next)

    private class FindWrappingNode(private val downstream: ClassVisitor) : ClassNode(Opcodes.ASM9) {
        override fun visitEnd() {
            val find = methods.singleOrNull { it.name == "find" }
            if (find != null) {
                val start = LabelNode()
                val end = LabelNode()
                val handler = LabelNode()
                find.instructions.insertBefore(find.instructions.first, start)
                find.instructions.add(end)
                find.instructions.add(handler)
                find.instructions.add(InsnNode(Opcodes.POP))
                find.instructions.add(InsnNode(Opcodes.ACONST_NULL))
                find.instructions.add(InsnNode(Opcodes.ARETURN))
                find.tryCatchBlocks = (find.tryCatchBlocks ?: mutableListOf()).also {
                    it.add(TryCatchBlockNode(start, end, handler, "java/lang/Throwable"))
                }
                if (find.maxStack < 1) find.maxStack = 1
            }
            methods.singleOrNull { it.name == "getAndAddInt" && it.desc == GET_AND_ADD_INT_DESC }?.let { m ->
                m.instructions = InsnList().apply {
                    add(VarInsnNode(Opcodes.ALOAD, 0))
                    add(VarInsnNode(Opcodes.LLOAD, 1))
                    add(VarInsnNode(Opcodes.ILOAD, 3))
                    add(MethodInsnNode(Opcodes.INVOKESTATIC, SHIM, "getAndAddInt", GET_AND_ADD_INT_DESC, false))
                    add(InsnNode(Opcodes.IRETURN))
                }
                m.tryCatchBlocks = mutableListOf()
                m.localVariables = null
                m.maxStack = 4
                m.maxLocals = 4
            }
            accept(downstream)
        }
    }

    internal companion object {
        const val TARGET = "com.intellij.util.containers.Unsafe"
        const val SHIM = "dev/minimalide/compat/jdt/VarHandleCompat"
        const val GET_AND_ADD_INT_DESC = "(Ljava/lang/Object;JI)I"
    }
}
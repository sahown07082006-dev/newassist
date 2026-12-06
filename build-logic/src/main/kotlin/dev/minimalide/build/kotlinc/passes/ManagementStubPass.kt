package dev.minimalide.build.kotlinc.passes

import dev.minimalide.build.kotlinc.ArtPatchPass

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.InsnNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.MethodNode
import org.objectweb.asm.tree.TypeInsnNode
import org.objectweb.asm.tree.VarInsnNode

class ManagementStubPass : ArtPatchPass {

    override val name: String = "java-lang-management-stub"

    private val targets: Set<String> = setOf(
        "org.jetbrains.kotlin.util.PerformanceManager",
        "org.jetbrains.kotlin.build.report.metrics.BuildMetricsReporterKt",
        "com.intellij.diagnostic.ThreadDumper",
        "com.intellij.openapi.util.LowMemoryWatcherManager",
        "com.intellij.openapi.util.LowMemoryWatcherManager\$2",
        "com.intellij.util.DebugAttachDetectorArgs",
    )

    override fun handles(classFqn: String): Boolean = classFqn in targets

    override fun visitor(classFqn: String, next: ClassVisitor): ClassVisitor = StubbingClassNode(next)

    private class StubbingClassNode(private val downstream: ClassVisitor) : ClassNode(Opcodes.ASM9) {
        override fun visitEnd() {
            for (method in methods) {
                if (method.name == "<init>" || method.name == "<clinit>") continue
                if (!touchesManagement(method)) continue
                val custom = customBodyFor(name, method)
                if (custom != null) applyBody(method, custom, maxStack = 2) else stubOut(method)
            }
            accept(downstream)
        }
    }

    private companion object {
        const val INTERNAL_PREFIX = "java/lang/management/"
        const val DESCRIPTOR_FRAGMENT = "Ljava/lang/management/"
        const val TIME_INTERNAL = "org/jetbrains/kotlin/util/Time"
        const val PERFORMANCE_MANAGER = "org/jetbrains/kotlin/util/PerformanceManager"

        fun touchesManagement(method: MethodNode): Boolean {
            var insn = method.instructions.first
            while (insn != null) {
                val hit = when (insn) {
                    is MethodInsnNode -> insn.owner.startsWith(INTERNAL_PREFIX)
                    is FieldInsnNode -> insn.owner.startsWith(INTERNAL_PREFIX) ||
                        insn.desc.contains(DESCRIPTOR_FRAGMENT)
                    else -> false
                }
                if (hit) return true
                insn = insn.next
            }
            return false
        }

        fun customBodyFor(ownerInternalName: String, method: MethodNode): InsnList? {
            if (ownerInternalName == PERFORMANCE_MANAGER &&
                method.name == "initializeCurrentThread" && method.desc == "()V"
            ) {
                return InsnList().apply {
                    add(VarInsnNode(Opcodes.ALOAD, 0))
                    add(MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Thread", "currentThread", "()Ljava/lang/Thread;", false))
                    add(FieldInsnNode(Opcodes.PUTFIELD, PERFORMANCE_MANAGER, "thread", "Ljava/lang/Thread;"))
                    add(InsnNode(Opcodes.RETURN))
                }
            }
            return null
        }

        fun stubOut(method: MethodNode) {
            applyBody(method, trivialBody(Type.getReturnType(method.desc)), maxStack = 8)
        }

        private fun applyBody(method: MethodNode, body: InsnList, maxStack: Int) {
            method.instructions = body
            method.tryCatchBlocks = ArrayList()
            method.localVariables = ArrayList()
            method.visibleLocalVariableAnnotations = null
            method.invisibleLocalVariableAnnotations = null
            method.maxStack = maxStack
            method.maxLocals = (Type.getArgumentsAndReturnSizes(method.desc) ushr 2) + 1
        }

        private fun trivialBody(returnType: Type): InsnList = InsnList().apply {
            if (returnType.internalName == TIME_INTERNAL) {
                add(TypeInsnNode(Opcodes.NEW, TIME_INTERNAL))
                add(InsnNode(Opcodes.DUP))
                add(InsnNode(Opcodes.LCONST_0))
                add(InsnNode(Opcodes.LCONST_0))
                add(InsnNode(Opcodes.LCONST_0))
                add(MethodInsnNode(Opcodes.INVOKESPECIAL, TIME_INTERNAL, "<init>", "(JJJ)V", false))
                add(InsnNode(Opcodes.ARETURN))
                return@apply
            }
            when (returnType.sort) {
                Type.VOID -> add(InsnNode(Opcodes.RETURN))
                Type.LONG -> { add(InsnNode(Opcodes.LCONST_0)); add(InsnNode(Opcodes.LRETURN)) }
                Type.FLOAT -> { add(InsnNode(Opcodes.FCONST_0)); add(InsnNode(Opcodes.FRETURN)) }
                Type.DOUBLE -> { add(InsnNode(Opcodes.DCONST_0)); add(InsnNode(Opcodes.DRETURN)) }
                Type.OBJECT, Type.ARRAY -> { add(InsnNode(Opcodes.ACONST_NULL)); add(InsnNode(Opcodes.ARETURN)) }
                else -> { add(InsnNode(Opcodes.ICONST_0)); add(InsnNode(Opcodes.IRETURN)) }
            }
        }
    }
}
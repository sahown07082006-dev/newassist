package dev.minimalide.build.kotlinc.passes

import dev.minimalide.build.kotlinc.ArtPatchPass

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Handle
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.FieldInsnNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.InsnNode
import org.objectweb.asm.tree.InvokeDynamicInsnNode
import org.objectweb.asm.tree.MethodNode

class FastJarCleanerArtPass : ArtPatchPass {

    override val name: String = "fastjar-cleaner-noop"

    override fun handles(classFqn: String): Boolean = classFqn == TARGET

    override fun visitor(classFqn: String, next: ClassVisitor): ClassVisitor = object : ClassNode(Opcodes.ASM9) {
        override fun visitEnd() {
            methods.add(
                MethodNode(Opcodes.ACC_STATIC or Opcodes.ACC_SYNTHETIC, NOOP_NAME, NOOP_DESC, null, null).apply {
                    instructions = InsnList().apply {
                        add(FieldInsnNode(Opcodes.GETSTATIC, UNIT, "INSTANCE", "L$UNIT;"))
                        add(InsnNode(Opcodes.ARETURN))
                    }
                    maxStack = 1
                    maxLocals = 1
                },
            )

            for (method in methods) {
                if (method.name == PROBE_NAME) {
                    method.instructions = InsnList().apply {
                        add(
                            InvokeDynamicInsnNode(
                                "invoke",
                                "()L$FUNCTION1;",
                                METAFACTORY,
                                Type.getMethodType("(Ljava/lang/Object;)Ljava/lang/Object;"),
                                Handle(Opcodes.H_INVOKESTATIC, TARGET_INTERNAL, NOOP_NAME, NOOP_DESC, false),
                                Type.getMethodType(NOOP_DESC),
                            ),
                        )
                        add(InsnNode(Opcodes.ARETURN))
                    }
                    method.tryCatchBlocks = ArrayList()
                    method.localVariables = ArrayList()
                    method.maxStack = 1
                    method.maxLocals = 0
                }
            }
            accept(next)
        }
    }

    private companion object {
        const val TARGET = "org.jetbrains.kotlin.cli.jvm.compiler.jarfs.FastJarFileSystemKt"
        const val TARGET_INTERNAL = "org/jetbrains/kotlin/cli/jvm/compiler/jarfs/FastJarFileSystemKt"
        const val PROBE_NAME = "prepareCleanerCallback"
        const val NOOP_NAME = "art\$noopUnmap"
        const val NOOP_DESC = "(Ljava/nio/ByteBuffer;)Lkotlin/Unit;"
        const val UNIT = "kotlin/Unit"
        const val FUNCTION1 = "kotlin/jvm/functions/Function1"

        val METAFACTORY = Handle(
            Opcodes.H_INVOKESTATIC,
            "java/lang/invoke/LambdaMetafactory",
            "metafactory",
            "(Ljava/lang/invoke/MethodHandles\$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;" +
                "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)" +
                "Ljava/lang/invoke/CallSite;",
            false,
        )
    }
}
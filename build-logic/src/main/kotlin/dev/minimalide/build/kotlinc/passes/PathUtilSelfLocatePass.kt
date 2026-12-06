package dev.minimalide.build.kotlinc.passes

import dev.minimalide.build.kotlinc.ArtPatchPass

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.ClassNode
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.InsnNode
import org.objectweb.asm.tree.LdcInsnNode
import org.objectweb.asm.tree.MethodInsnNode
import org.objectweb.asm.tree.TypeInsnNode

class PathUtilSelfLocatePass : ArtPatchPass {

    override val name: String = "pathutil-self-locate-redirect"

    override fun handles(classFqn: String): Boolean = classFqn == TARGET

    override fun visitor(classFqn: String, next: ClassVisitor): ClassVisitor = object : ClassNode(Opcodes.ASM9) {
        override fun visitEnd() {
            for (method in methods) {
                if (method.name == "getResourcePathForClass" && method.desc == GET_RESOURCE_PATH_DESC) {
                    method.instructions = InsnList().apply {
                        add(TypeInsnNode(Opcodes.NEW, "java/io/File"))
                        add(InsnNode(Opcodes.DUP))
                        add(LdcInsnNode(HOME_PROPERTY))
                        add(LdcInsnNode(UNSET_DEFAULT))
                        add(
                            MethodInsnNode(
                                Opcodes.INVOKESTATIC, "java/lang/System", "getProperty",
                                "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false,
                            ),
                        )
                        add(MethodInsnNode(Opcodes.INVOKESPECIAL, "java/io/File", "<init>", "(Ljava/lang/String;)V", false))
                        add(InsnNode(Opcodes.ARETURN))
                    }
                    method.tryCatchBlocks = ArrayList()
                    method.localVariables = ArrayList()
                    method.maxStack = 4
                    method.maxLocals = 1
                }
            }
            accept(next)
        }
    }

    private companion object {
        const val TARGET = "org.jetbrains.kotlin.utils.PathUtil"
        const val GET_RESOURCE_PATH_DESC = "(Ljava/lang/Class;)Ljava/io/File;"
        const val HOME_PROPERTY = "kotlinc.art.home"
        const val UNSET_DEFAULT = "/nonexistent-kotlinc-home"
    }
}
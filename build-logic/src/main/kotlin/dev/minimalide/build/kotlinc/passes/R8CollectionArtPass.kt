package dev.minimalide.build.kotlinc.passes

import dev.minimalide.build.kotlinc.ArtPatchPass

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class R8CollectionArtPass : ArtPatchPass {

    override val name: String = "r8-java11-collection-backport"

    override fun handles(classFqn: String): Boolean = classFqn.startsWith("com.android.tools.r8.")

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
                private var deeper = false

                override fun visitMethodInsn(
                    opcode: Int,
                    owner: String,
                    methodName: String,
                    methodDescriptor: String,
                    isInterface: Boolean,
                ) {
                    val instance = opcode == Opcodes.INVOKEINTERFACE || opcode == Opcodes.INVOKEVIRTUAL
                    if (instance && methodName == "toArray" && methodDescriptor == TO_ARRAY_GENERATOR && isCollection(owner)) {
                        super.visitInsn(Opcodes.ICONST_0)
                        super.visitMethodInsn(Opcodes.INVOKEINTERFACE, INT_FUNCTION, "apply", "(I)Ljava/lang/Object;", true)
                        super.visitTypeInsn(Opcodes.CHECKCAST, "[Ljava/lang/Object;")
                        super.visitMethodInsn(Opcodes.INVOKEINTERFACE, COLLECTION, "toArray", "([Ljava/lang/Object;)[Ljava/lang/Object;", true)
                        deeper = true
                        return
                    }
                    if (opcode == Opcodes.INVOKEVIRTUAL && owner == BYTE_STREAM && methodName == "toString" &&
                        methodDescriptor == "(L$CHARSET;)Ljava/lang/String;"
                    ) {
                        super.visitInsn(Opcodes.SWAP)
                        super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, BYTE_STREAM, "toByteArray", "()[B", false)
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, BYTE_BUFFER, "wrap", "([B)L$BYTE_BUFFER;", false)
                        super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, CHARSET, "decode", "(L$BYTE_BUFFER;)Ljava/nio/CharBuffer;", false)
                        super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/nio/CharBuffer", "toString", "()Ljava/lang/String;", false)
                        return
                    }
                    super.visitMethodInsn(opcode, owner, methodName, methodDescriptor, isInterface)
                }

                override fun visitMaxs(maxStack: Int, maxLocals: Int) {
                    super.visitMaxs(if (deeper) maxStack + 1 else maxStack, maxLocals)
                }
            }
        }
    }

    private companion object {
        fun isCollection(owner: String): Boolean = owner.startsWith("java/util/") && !owner.startsWith("java/util/stream/")

        const val TO_ARRAY_GENERATOR = "(Ljava/util/function/IntFunction;)[Ljava/lang/Object;"
        const val INT_FUNCTION = "java/util/function/IntFunction"
        const val COLLECTION = "java/util/Collection"
        const val BYTE_STREAM = "java/io/ByteArrayOutputStream"
        const val CHARSET = "java/nio/charset/Charset"
        const val BYTE_BUFFER = "java/nio/ByteBuffer"
    }
}
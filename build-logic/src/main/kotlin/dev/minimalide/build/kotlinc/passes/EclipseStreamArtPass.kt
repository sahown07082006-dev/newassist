package dev.minimalide.build.kotlinc.passes

import dev.minimalide.build.kotlinc.ArtPatchPass

import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Handle
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

class EclipseStreamArtPass : ArtPatchPass {

    override val name: String = "eclipse-stream-backport"

    override fun handles(classFqn: String): Boolean = PREFIXES.any { classFqn.startsWith(it) }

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
                    val shim = shimFor(opcode == Opcodes.INVOKESTATIC, owner, methodName, methodDescriptor)
                    if (shim != null) {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, SHIM, shim.first, shim.second, false)
                        return
                    }
                    super.visitMethodInsn(opcode, owner, methodName, methodDescriptor, isInterface)
                }

                override fun visitInvokeDynamicInsn(
                    callSiteName: String,
                    callSiteDescriptor: String,
                    bootstrapMethodHandle: Handle,
                    vararg bootstrapMethodArguments: Any?,
                ) {
                    val remapped = Array(bootstrapMethodArguments.size) { i ->
                        val argument = bootstrapMethodArguments[i]
                        if (argument is Handle) shimHandle(argument) else argument
                    }
                    super.visitInvokeDynamicInsn(callSiteName, callSiteDescriptor, bootstrapMethodHandle, *remapped)
                }
            }
        }

        private fun shimHandle(handle: Handle): Handle {
            val shim = shimFor(handle.tag == Opcodes.H_INVOKESTATIC, handle.owner, handle.name, handle.desc)
                ?: return handle
            return Handle(Opcodes.H_INVOKESTATIC, SHIM, shim.first, shim.second, false)
        }

        private fun shimFor(isStatic: Boolean, owner: String, name: String, descriptor: String): Pair<String, String>? =
            if (isStatic) STATIC["$owner.$name$descriptor"]
            else if (owner in RECEIVERS) INSTANCE["$name$descriptor"]
            else null
    }

    private companion object {
        val PREFIXES = listOf("org.eclipse.", "com.android.tools.r8.")

        const val INPUT_STREAM = "java/io/InputStream"
        const val OUTPUT_STREAM = "java/io/OutputStream"
        const val SHIM = "dev/minimalide/compat/jdt/InputStreamCompat"

        val RECEIVERS = setOf(INPUT_STREAM)

        val INSTANCE = mapOf(
            "readAllBytes()[B" to ("readAllBytes" to "(L$INPUT_STREAM;)[B"),
            "readNBytes(I)[B" to ("readNBytes" to "(L$INPUT_STREAM;I)[B"),
            "readNBytes([BII)I" to ("readNBytes" to "(L$INPUT_STREAM;[BII)I"),
            "transferTo(L$OUTPUT_STREAM;)J" to ("transferTo" to "(L$INPUT_STREAM;L$OUTPUT_STREAM;)J"),
        )

        val STATIC = mapOf(
            "$INPUT_STREAM.nullInputStream()L$INPUT_STREAM;" to ("nullInputStream" to "()L$INPUT_STREAM;"),
            "$OUTPUT_STREAM.nullOutputStream()L$OUTPUT_STREAM;" to ("nullOutputStream" to "()L$OUTPUT_STREAM;"),
        )
    }
}
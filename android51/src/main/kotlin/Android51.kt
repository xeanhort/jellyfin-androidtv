import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.FramesComputationMode
import com.android.build.api.instrumentation.InstrumentationParameters
import com.android.build.api.instrumentation.InstrumentationScope
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.Type
import org.objectweb.asm.commons.ClassRemapper
import org.objectweb.asm.commons.Remapper
import javax.inject.Inject

class Android51Plugin : Plugin<Project> {
	override fun apply(project: Project) = project.pluginManager.withPlugin("com.android.application") {
		val sound = project.configurations.create("sound51")
		project.dependencies.add(sound.name, "org.jellyfin.media3:media3-ffmpeg-decoder:1.8.0+1@aar")

		project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java).onVariants { variant ->
			val task = project.tasks.register(variant.name + "Sound51", Sound51::class.java) { library.from(sound) }
			variant.sources.jniLibs?.addGeneratedSourceDirectory(task, Sound51::folder)
			variant.packaging.jniLibs.pickFirsts.add("**/libffmpegJNI.so")

			variant.instrumentation.transformClassesWith(Android51::class.java, InstrumentationScope.ALL) {}
			variant.instrumentation.setAsmFramesComputationMode(FramesComputationMode.COPY_FRAMES)
		}

		// What GitHub builds for each branch is assembleDebug, but only the release is fast enough to be used
		project.afterEvaluate { tasks.named("assembleDebug") { setDependsOn(listOf("assembleRelease")) } }
	}
}

/** Android 5.1 can't load the library that decodes sound since 1.9.0. The one before has the same functions. */
abstract class Sound51 @Inject constructor(private val files: FileSystemOperations, private val archives: ArchiveOperations) : DefaultTask() {
	@get:InputFiles
	abstract val library: ConfigurableFileCollection

	@get:OutputDirectory
	abstract val folder: DirectoryProperty

	@TaskAction
	fun run() {
		files.sync {
			from(archives.zipTree(library.singleFile)) {
				include("jni/**")
				eachFile { path = path.removePrefix("jni/") }
				includeEmptyDirs = false
			}
			into(folder)
		}
	}
}

/**
 * Makes the app and its libraries run on Android 5.1, one version below what they are written for: whatever they use
 * that only exists since Android 6 is replaced with the classes in org.jellyfin.androidtv.android51, in every class.
 */
abstract class Android51 : AsmClassVisitorFactory<InstrumentationParameters.None> {
	override fun isInstrumentable(classData: ClassData) = !classData.className.startsWith(OURS.replace('/', '.'))

	override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor {
		val name = classContext.currentClassData.className
		return Calls(instrumentationContext.apiVersion.get(), name, ClassRemapper(nextClassVisitor, Classes)) { owner ->
			classContext.loadClassData(owner.replace('/', '.'))?.superClasses.orEmpty().map { it.replace('.', '/') }
		}
	}

	private object Classes : Remapper() {
		override fun map(internalName: String) = CLASSES[internalName]?.let { OURS + it } ?: internalName
	}

	private class Calls(
		private val api: Int,
		private val className: String,
		next: ClassVisitor,
		private val parents: (String) -> List<String>,
	) : ClassVisitor(api, next) {
		private var soundReady = className !in SOUND

		override fun visitEnd() {
			check(soundReady) { "Media3 has changed: $className" }
			super.visitEnd()
		}

		override fun visitMethod(access: Int, name: String, descriptor: String, signature: String?, exceptions: Array<out String>?): MethodVisitor? {
			val next = super.visitMethod(access, name, descriptor, signature, exceptions) ?: return null
			val method = name

			// The decoders can't move to another surface: start them again instead, as Media3 did for Android 5
			if (className == "androidx.media3.exoplayer.video.MediaCodecVideoRenderer" && name == "codecNeedsSetOutputSurfaceWorkaround") {
				next.visitCode()
				next.visitInsn(Opcodes.ICONST_1)
				next.visitInsn(Opcodes.IRETURN)
				next.visitMaxs(1, Type.getArgumentsAndReturnSizes(descriptor) shr 2)
				next.visitEnd()
				return null
			}

			// Compose's way of finding out where a view is takes most of the time on the main thread
			if (className == "androidx.compose.ui.platform.CalculateMatrixToWindowApi21" && name.startsWith("calculateMatrixToWindow")) {
				check(descriptor == "(Landroid/view/View;[F[F[I)V") { "Compose has changed: $name$descriptor" }
				next.visitCode()
				next.visitVarInsn(Opcodes.ALOAD, 1)
				next.visitVarInsn(Opcodes.ALOAD, 2)
				next.visitVarInsn(Opcodes.ALOAD, 4)
				next.visitMethodInsn(Opcodes.INVOKESTATIC, OURS + "Android51", "matrixToWindow", "(Landroid/view/View;[F[I)V", false)
				next.visitInsn(Opcodes.RETURN)
				next.visitMaxs(3, 5)
				next.visitEnd()
				return null
			}

			return object : MethodVisitor(api, next) {
				override fun visitMethodInsn(opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean) {
					val base = METHODS[name + descriptor]?.let { bases -> bases.firstOrNull { it == owner } ?: if (owner.startsWith("[")) null else parents(owner).firstOrNull { it in bases } }
					when {
						base == null || owner in CLASSES -> super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)
						// super.method(): Android 5.1 doesn't have it, there is nothing to call
						opcode == Opcodes.INVOKESPECIAL -> {
							for (type in Type.getArgumentTypes(descriptor).reversed()) super.visitInsn(if (type.size == 2) Opcodes.POP2 else Opcodes.POP)
							super.visitInsn(Opcodes.POP)
							when (Type.getReturnType(descriptor).sort) {
								Type.VOID -> Unit
								Type.OBJECT, Type.ARRAY -> super.visitInsn(Opcodes.ACONST_NULL)
								else -> super.visitInsn(Opcodes.ICONST_0)
							}
						}
						opcode == Opcodes.INVOKESTATIC -> super.visitMethodInsn(Opcodes.INVOKESTATIC, OURS + "Android51", name, descriptor, false)
						else -> super.visitMethodInsn(Opcodes.INVOKESTATIC, OURS + "Android51", name, "(L$base;" + descriptor.substring(1), false)
					}
					// Dolby sound can only be written while it plays: see DolbyTrack
					if (className in SOUND && method == "isReady" && name == "hasPendingData") {
						super.visitVarInsn(Opcodes.ALOAD, 0)
						super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, className.replace('.', '/'), "isReadyForDecoding", "()Z", false)
						super.visitMethodInsn(Opcodes.INVOKESTATIC, OURS + "Android51", "soundReady", "(ZZ)Z", false)
						soundReady = true
					}
				}

				override fun visitFieldInsn(opcode: Int, owner: String, name: String, descriptor: String) {
					when {
						owner == "android/view/accessibility/AccessibilityNodeInfo\$AccessibilityAction" && name in ACTIONS -> super.visitInsn(Opcodes.ACONST_NULL)
						// Media3 has kept its cures for Android 5's decoders, but only applies them on Android 6
						owner == "android/os/Build\$VERSION" && name == "SDK_INT" && className.startsWith("androidx.media3.") ->
							super.visitMethodInsn(Opcodes.INVOKESTATIC, OURS + "Android51", "media3Version", "()I", false)
						owner == "android/view/WindowManager\$LayoutParams" && name == "preferredDisplayModeId" -> when (opcode) {
							Opcodes.PUTFIELD -> super.visitInsn(Opcodes.POP2)
							else -> {
								super.visitInsn(Opcodes.POP)
								super.visitInsn(Opcodes.ICONST_0)
							}
						}
						else -> super.visitFieldInsn(opcode, owner, name, descriptor)
					}
				}
			}
		}
	}

	private companion object {
		const val OURS = "org/jellyfin/androidtv/android51/"

		val SOUND = setOf("androidx.media3.exoplayer.audio.MediaCodecAudioRenderer", "androidx.media3.exoplayer.audio.DecoderAudioRenderer")

		/** Missing classes, and the one of ours that does their job. */
		val CLASSES = mapOf(
			"android/graphics/drawable/Animatable2\$AnimationCallback" to "AnimationCallback",
			"android/media/AudioDeviceCallback" to "AudioDeviceCallback",
			"android/media/AudioDeviceInfo" to "AudioDeviceInfo",
			"android/media/AudioTrack\$Builder" to "AudioTrackBuilder",
			"android/media/MediaCodec\$OnFrameRenderedListener" to "OnFrameRenderedListener",
			"android/media/MediaDataSource" to "MediaDataSource",
			"android/media/MediaDrmResetException" to "MediaDrmResetException",
			"android/media/PlaybackParams" to "PlaybackParams",
			"android/security/NetworkSecurityPolicy" to "NetworkSecurityPolicy",
			"android/text/StaticLayout\$Builder" to "StaticLayoutBuilder",
			"android/view/ActionMode\$Callback2" to "ActionModeCallback",
			"android/view/Display\$Mode" to "DisplayMode",
			"android/view/ViewStructure" to "ViewStructure",
		)

		val ACTIONS = setOf("ACTION_CONTEXT_CLICK", "ACTION_SCROLL_DOWN", "ACTION_SCROLL_LEFT", "ACTION_SCROLL_RIGHT", "ACTION_SCROLL_TO_POSITION", "ACTION_SCROLL_UP", "ACTION_SHOW_ON_SCREEN")

		/** Missing methods of classes that do exist: the same call goes to a static method of Android51 with the same name. */
		val METHODS = """
			android/app/Activity.onRequestPermissionsResult(I[Ljava/lang/String;[I)V
			android/app/Activity.requestPermissions([Ljava/lang/String;I)V
			android/app/Activity.shouldShowRequestPermissionRationale(Ljava/lang/String;)Z
			android/app/AppOpsManager.noteProxyOpNoThrow(Ljava/lang/String;Ljava/lang/String;)I
			android/app/AppOpsManager.permissionToOp(Ljava/lang/String;)Ljava/lang/String;
			android/content/Context.checkSelfPermission(Ljava/lang/String;)I
			android/content/Context.getColor(I)I
			android/content/Context.getSystemService(Ljava/lang/Class;)Ljava/lang/Object;
			android/content/res/Resources.getColor(ILandroid/content/res/Resources${'$'}Theme;)I
			android/content/res/Resources.getColorStateList(ILandroid/content/res/Resources${'$'}Theme;)Landroid/content/res/ColorStateList;
			android/graphics/Paint.hasGlyph(Ljava/lang/String;)Z
			android/graphics/drawable/Drawable.setLayoutDirection(I)Z
			android/media/AudioManager.getDevices(I)[Landroid/media/AudioDeviceInfo;
			android/media/AudioManager.isStreamMute(I)Z
			android/media/AudioManager.registerAudioDeviceCallback(Landroid/media/AudioDeviceCallback;Landroid/os/Handler;)V
			android/media/AudioManager.unregisterAudioDeviceCallback(Landroid/media/AudioDeviceCallback;)V
			android/media/AudioTrack.getBufferSizeInFrames()I
			android/media/AudioTrack.getPlaybackParams()Landroid/media/PlaybackParams;
			android/media/AudioTrack.setPlaybackParams(Landroid/media/PlaybackParams;)V
			android/media/AudioTrack.setPreferredDevice(Landroid/media/AudioDeviceInfo;)Z
			android/media/MediaCodec.setOnFrameRenderedListener(Landroid/media/MediaCodec${'$'}OnFrameRenderedListener;Landroid/os/Handler;)V
			android/media/MediaCodec${'$'}CodecException.getErrorCode()I
			android/media/MediaCodecInfo${'$'}CodecCapabilities.getMaxSupportedInstances()I
			android/media/MediaDescription.getMediaUri()Landroid/net/Uri;
			android/media/MediaDescription${'$'}Builder.setMediaUri(Landroid/net/Uri;)Landroid/media/MediaDescription${'$'}Builder;
			android/media/MediaMetadataRetriever.setDataSource(Landroid/media/MediaDataSource;)V
			android/net/ConnectivityManager.getActiveNetwork()Landroid/net/Network;
			android/os/Parcel.readTypedObject(Landroid/os/Parcelable${'$'}Creator;)Ljava/lang/Object;
			android/os/Parcel.writeTypedObject(Landroid/os/Parcelable;I)V
			android/view/ActionMode.invalidateContentRect()V
			android/view/Display.getMode()Landroid/view/Display${'$'}Mode;
			android/view/Display.getSupportedModes()[Landroid/view/Display${'$'}Mode;
			android/view/View.getAccessibilityClassName()Ljava/lang/CharSequence;
			android/view/View.getForeground()Landroid/graphics/drawable/Drawable;
			android/view/View.setForeground(Landroid/graphics/drawable/Drawable;)V
			android/view/View.getRootWindowInsets()Landroid/view/WindowInsets;
			android/view/View.startActionMode(Landroid/view/ActionMode${'$'}Callback;I)Landroid/view/ActionMode;
			android/view/View.dispatchProvideStructure(Landroid/view/ViewStructure;)V
			android/view/ViewGroup.dispatchProvideStructure(Landroid/view/ViewStructure;)V
			android/view/accessibility/AccessibilityNodeInfo.isContextClickable()Z
			android/widget/TextView.getBreakStrategy()I
			android/widget/TextView.getHyphenationFrequency()I
			android/widget/TextView.setBreakStrategy(I)V
			android/widget/TextView.setHyphenationFrequency(I)V
			android/widget/TextView.setCompoundDrawableTintList(Landroid/content/res/ColorStateList;)V
			android/widget/TextView.setCompoundDrawableTintMode(Landroid/graphics/PorterDuff${'$'}Mode;)V
		""".trim().lines().map { it.trim() }.groupBy({ it.substringAfter('.') }, { it.substringBefore('.') }).mapValues { it.value.toSet() }
	}
}

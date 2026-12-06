package dev.minimalide.engine.project

import dev.minimalide.engine.model.ProjectConfig
import dev.minimalide.engine.model.SourceLanguage
import dev.minimalide.engine.model.TemplateKind
import java.io.File

object AndroidTemplates {

    const val LATEST_COMPILE_SDK = 36
    const val DEFAULT_MIN_SDK = 26

    fun dependenciesFor(template: TemplateKind): List<String> = when (template) {
        TemplateKind.BASIC_APP -> emptyList()
        TemplateKind.MATERIAL_YOU -> listOf(
            "com.google.android.material:material:1.14.0",
            "androidx.appcompat:appcompat:1.7.0",
        )
        TemplateKind.JETPACK_COMPOSE -> listOf(
            "androidx.activity:activity-compose:1.13.0",
            "androidx.compose.runtime:runtime:1.11.2",
            "androidx.compose.foundation:foundation:1.11.2",
            "androidx.compose.ui:ui:1.11.2",
            "androidx.compose.material3:material3:1.4.0",
        )
    }

    fun generate(
        rootDir: File,
        appName: String,
        packageName: String,
        template: TemplateKind,
        language: SourceLanguage,
        minSdk: Int,
        targetSdk: Int,
    ): ProjectConfig {
        val effectiveLanguage = if (template == TemplateKind.JETPACK_COMPOSE) SourceLanguage.KOTLIN else language
        val effectiveMinSdk = minSdk.coerceAtLeast(template.minSdkFloor)
        val deps = dependenciesFor(template)

        rootDir.mkdirs()
        writeRootFiles(rootDir, appName, template)
        writeAppBuildFile(rootDir, packageName, template, effectiveLanguage, effectiveMinSdk, targetSdk, deps)
        writeManifestAndRes(rootDir, appName, packageName, template)
        writeMainActivity(rootDir, packageName, template, effectiveLanguage)

        return ProjectConfig(
            name = appName,
            rootPath = rootDir.absolutePath,
            packageName = packageName,
            language = effectiveLanguage,
            template = template,
            compileSdk = LATEST_COMPILE_SDK,
            minSdk = effectiveMinSdk,
            targetSdk = targetSdk,
            composeEnabled = template == TemplateKind.JETPACK_COMPOSE,
            dependencies = deps,
        )
    }

    private fun writeRootFiles(rootDir: File, appName: String, template: TemplateKind) {
        write(
            File(rootDir, "settings.gradle.kts"),
            """
            pluginManagement {
                repositories {
                    google()
                    mavenCentral()
                    gradlePluginPortal()
                }
            }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories {
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "$appName"
            include(":app")
            """.trimIndent() + "\n",
        )

        val composePlugin = if (template == TemplateKind.JETPACK_COMPOSE) {
            "\n    id(\"org.jetbrains.kotlin.plugin.compose\") version \"2.4.20\" apply false"
        } else ""

        write(
            File(rootDir, "build.gradle.kts"),
            """
            plugins {
                id("com.android.application") version "9.2.1" apply false
                id("org.jetbrains.kotlin.android") version "2.4.20" apply false$composePlugin
            }
            """.trimIndent() + "\n",
        )

        write(
            File(rootDir, "gradle.properties"),
            """
            org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g
            org.gradle.workers.max=2
            android.useAndroidX=true
            android.nonTransitiveRClass=true
            """.trimIndent() + "\n",
        )
    }

    private fun writeAppBuildFile(
        rootDir: File,
        packageName: String,
        template: TemplateKind,
        language: SourceLanguage,
        minSdk: Int,
        targetSdk: Int,
        deps: List<String>,
    ) {
        val pluginsBlock = buildString {
            appendLine("    id(\"com.android.application\")")
            if (language == SourceLanguage.KOTLIN) {
                appendLine("    id(\"org.jetbrains.kotlin.android\")")
            }
            if (template == TemplateKind.JETPACK_COMPOSE) {
                appendLine("    id(\"org.jetbrains.kotlin.plugin.compose\")")
            }
        }.trimEnd()

        val buildFeaturesBlock = if (template == TemplateKind.JETPACK_COMPOSE) {
            """
                buildFeatures {
                    compose = true
                }
            """.trimIndent() + "\n"
        } else ""

        val depsBlock = if (deps.isEmpty()) {
            "    // Dependency-free starter app"
        } else {
            deps.joinToString("\n") { "    implementation(\"$it\")" }
        }

        write(
            File(rootDir, "app/build.gradle.kts"),
            """
            plugins {
            $pluginsBlock
            }

            android {
                namespace = "$packageName"
                compileSdk = $LATEST_COMPILE_SDK

                defaultConfig {
                    applicationId = "$packageName"
                    minSdk = $minSdk
                    targetSdk = $targetSdk
                    versionCode = 1
                    versionName = "1.0"
                }

                buildTypes {
                    release {
                        isMinifyEnabled = false
                        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
                    }
                }

                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
            $buildFeaturesBlock}

            dependencies {
            $depsBlock
            }
            """.trimIndent() + "\n",
        )

        write(
            File(rootDir, "app/proguard-rules.pro"),
            """
            # Add project-specific ProGuard/R8 keep rules here.
            """.trimIndent() + "\n",
        )
    }

    private fun writeManifestAndRes(
        rootDir: File,
        appName: String,
        packageName: String,
        template: TemplateKind,
    ) {
        write(
            File(rootDir, "app/src/main/AndroidManifest.xml"),
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application
                    android:allowBackup="true"
                    android:icon="@mipmap/ic_launcher"
                    android:label="@string/app_name"
                    android:roundIcon="@mipmap/ic_launcher"
                    android:supportsRtl="true"
                    android:theme="@style/Theme.App">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """.trimIndent() + "\n",
        )

        val extraStrings = if (template == TemplateKind.MATERIAL_YOU) {
            "\n    <string name=\"fab_description\">Action</string>\n    <string name=\"fab_clicked\">FAB clicked!</string>"
        } else ""

        write(
            File(rootDir, "app/src/main/res/values/strings.xml"),
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="app_name">$appName</string>
                <string name="hello_world">Hello, Android!</string>$extraStrings
            </resources>
            """.trimIndent() + "\n",
        )

        write(
            File(rootDir, "app/src/main/res/values/colors.xml"),
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <color name="primary">#FF5B5CE2</color>
                <color name="on_primary">#FFFFFFFF</color>
                <color name="ic_launcher_background">#FF5B5CE2</color>
            </resources>
            """.trimIndent() + "\n",
        )

        val themeParent = when (template) {
            TemplateKind.BASIC_APP -> "android:Theme.Material.Light.DarkActionBar"
            TemplateKind.MATERIAL_YOU -> "Theme.Material3.DynamicColors.DayNight"
            TemplateKind.JETPACK_COMPOSE -> "android:Theme.Material.Light.NoActionBar"
        }
        val themeBody = if (template == TemplateKind.JETPACK_COMPOSE) "" else {
            "\n        <item name=\"android:colorPrimary\">@color/primary</item>"
        }

        write(
            File(rootDir, "app/src/main/res/values/themes.xml"),
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <style name="Theme.App" parent="$themeParent">$themeBody
                </style>
            </resources>
            """.trimIndent() + "\n",
        )

        write(
            File(rootDir, "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml"),
            """
            <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
                <background android:drawable="@color/ic_launcher_background" />
                <foreground android:drawable="@drawable/ic_launcher_foreground" />
            </adaptive-icon>
            """.trimIndent() + "\n",
        )

        write(
            File(rootDir, "app/src/main/res/drawable/ic_launcher_foreground.xml"),
            """
            <vector xmlns:android="http://schemas.android.com/apk/res/android"
                android:width="108dp"
                android:height="108dp"
                android:viewportWidth="108"
                android:viewportHeight="108">
                <path
                    android:fillColor="#FFFFFFFF"
                    android:pathData="M54,30L76,74H65.5L60.8,64H47.2L42.5,74H32L54,30ZM54,45.5L50.3,54H57.7L54,45.5Z" />
            </vector>
            """.trimIndent() + "\n",
        )

        when (template) {
            TemplateKind.BASIC_APP -> write(
                File(rootDir, "app/src/main/res/layout/activity_main.xml"),
                """
                <?xml version="1.0" encoding="utf-8"?>
                <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                    android:layout_width="match_parent"
                    android:layout_height="match_parent"
                    android:gravity="center"
                    android:orientation="vertical">

                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="@string/hello_world"
                        android:textSize="22sp" />
                </LinearLayout>
                """.trimIndent() + "\n",
            )
            TemplateKind.MATERIAL_YOU -> write(
                File(rootDir, "app/src/main/res/layout/activity_main.xml"),
                """
                <?xml version="1.0" encoding="utf-8"?>
                <androidx.coordinatorlayout.widget.CoordinatorLayout
                    xmlns:android="http://schemas.android.com/apk/res/android"
                    android:id="@+id/main"
                    android:layout_width="match_parent"
                    android:layout_height="match_parent">

                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout_gravity="center"
                        android:text="@string/hello_world"
                        android:textAppearance="?attr/textAppearanceHeadlineSmall" />

                    <com.google.android.material.floatingactionbutton.FloatingActionButton
                        android:id="@+id/fab"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:layout_gravity="bottom|end"
                        android:layout_margin="16dp"
                        android:contentDescription="@string/fab_description"
                        android:src="@android:drawable/ic_input_add" />
                </androidx.coordinatorlayout.widget.CoordinatorLayout>
                """.trimIndent() + "\n",
            )
            TemplateKind.JETPACK_COMPOSE -> Unit
        }
    }

    private fun writeMainActivity(
        rootDir: File,
        packageName: String,
        template: TemplateKind,
        language: SourceLanguage,
    ) {
        val pkgPath = packageName.replace('.', '/')
        val srcRoot = if (language == SourceLanguage.KOTLIN) "app/src/main/kotlin" else "app/src/main/java"
        val ext = if (language == SourceLanguage.KOTLIN) "kt" else "java"
        val file = File(rootDir, "$srcRoot/$pkgPath/MainActivity.$ext")

        val code = when (template) {
            TemplateKind.BASIC_APP -> if (language == SourceLanguage.KOTLIN) {
                """
                package $packageName

                import android.app.Activity
                import android.os.Bundle

                class MainActivity : Activity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        setContentView(R.layout.activity_main)
                    }
                }
                """.trimIndent() + "\n"
            } else {
                """
                package $packageName;

                import android.app.Activity;
                import android.os.Bundle;

                public class MainActivity extends Activity {
                    @Override
                    protected void onCreate(Bundle savedInstanceState) {
                        super.onCreate(savedInstanceState);
                        setContentView(R.layout.activity_main);
                    }
                }
                """.trimIndent() + "\n"
            }

            TemplateKind.MATERIAL_YOU -> if (language == SourceLanguage.KOTLIN) {
                """
                package $packageName

                import android.os.Bundle
                import androidx.activity.enableEdgeToEdge
                import androidx.appcompat.app.AppCompatActivity
                import androidx.core.view.ViewCompat
                import androidx.core.view.WindowInsetsCompat
                import com.google.android.material.floatingactionbutton.FloatingActionButton
                import com.google.android.material.snackbar.Snackbar

                class MainActivity : AppCompatActivity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        enableEdgeToEdge()
                        setContentView(R.layout.activity_main)
                        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
                            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                            v.setPadding(bars.left, 0, bars.right, bars.bottom)
                            insets
                        }
                        findViewById<FloatingActionButton>(R.id.fab).setOnClickListener { view ->
                            Snackbar.make(view, R.string.fab_clicked, Snackbar.LENGTH_SHORT).show()
                        }
                    }
                }
                """.trimIndent() + "\n"
            } else {
                """
                package $packageName;

                import android.os.Bundle;
                import androidx.activity.EdgeToEdge;
                import androidx.appcompat.app.AppCompatActivity;
                import androidx.core.graphics.Insets;
                import androidx.core.view.ViewCompat;
                import androidx.core.view.WindowInsetsCompat;
                import com.google.android.material.floatingactionbutton.FloatingActionButton;
                import com.google.android.material.snackbar.Snackbar;

                public class MainActivity extends AppCompatActivity {
                    @Override
                    protected void onCreate(Bundle savedInstanceState) {
                        super.onCreate(savedInstanceState);
                        EdgeToEdge.enable(this);
                        setContentView(R.layout.activity_main);
                        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
                            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                            v.setPadding(bars.left, 0, bars.right, bars.bottom);
                            return insets;
                        });
                        FloatingActionButton fab = findViewById(R.id.fab);
                        fab.setOnClickListener(v -> Snackbar.make(v, R.string.fab_clicked, Snackbar.LENGTH_SHORT).show());
                    }
                }
                """.trimIndent() + "\n"
            }

            TemplateKind.JETPACK_COMPOSE -> """
                package $packageName

                import android.os.Bundle
                import androidx.activity.ComponentActivity
                import androidx.activity.compose.setContent
                import androidx.activity.enableEdgeToEdge
                import androidx.compose.foundation.layout.Box
                import androidx.compose.foundation.layout.fillMaxSize
                import androidx.compose.foundation.layout.safeDrawingPadding
                import androidx.compose.material3.MaterialTheme
                import androidx.compose.material3.Surface
                import androidx.compose.material3.Text
                import androidx.compose.runtime.Composable
                import androidx.compose.ui.Alignment
                import androidx.compose.ui.Modifier

                class MainActivity : ComponentActivity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        enableEdgeToEdge()
                        setContent {
                            MaterialTheme {
                                Surface(Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Greeting("Android")
                                    }
                                }
                            }
                        }
                    }
                }

                @Composable
                fun Greeting(name: String) {
                    Text(text = "Hello, ${'$'}name!", style = MaterialTheme.typography.headlineMedium)
                }
            """.trimIndent() + "\n"
        }

        write(file, code)
    }

    private fun write(file: File, text:String) {
        file.parentFile?.mkdirs()
        file.writeText(text, Charsets.UTF_8)
    }
}

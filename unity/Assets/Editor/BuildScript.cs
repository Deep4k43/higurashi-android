using System;
using System.IO;
using UnityEditor;
using UnityEditor.Build.Reporting;
using UnityEngine;

/// Exports an Android Studio Gradle project so the Compose picker can be the
/// app module and Unity becomes the :unityLibrary module.
public static class BuildScript
{
    public static void BuildAndroidProject()
    {
        string outDir = Arg("-customBuildPath", "build/Android");
        Directory.CreateDirectory(outDir);

        PlayerSettings.companyName = "sevenmod";
        PlayerSettings.productName = "Higurashi";
        PlayerSettings.applicationIdentifier = "dev.sevenmod.higurashi";
        PlayerSettings.defaultInterfaceOrientation = UIOrientation.LandscapeLeft;
        PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARM64;
        PlayerSettings.SetScriptingBackend(BuildTargetGroup.Android, ScriptingImplementation.IL2CPP);
        PlayerSettings.SetApiCompatibilityLevel(BuildTargetGroup.Android, ApiCompatibilityLevel.NET_4_6);
        PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel24;
        PlayerSettings.Android.targetSdkVersion = AndroidSdkVersions.AndroidApiLevelAuto;
        PlayerSettings.Android.forceSDCardPermission = true;
        PlayerSettings.gpuSkinning = true;

        EditorUserBuildSettings.exportAsGoogleAndroidProject = true;
        EditorUserBuildSettings.androidBuildSystem = AndroidBuildSystem.Gradle;
        EditorUserBuildSettings.buildAppBundle = false;

        var opts = new BuildPlayerOptions
        {
            scenes = new[] { "Assets/Scenes/Boot.unity" },
            locationPathName = outDir,
            target = BuildTarget.Android,
            targetGroup = BuildTargetGroup.Android,
            options = BuildOptions.None
        };

        BuildReport report = BuildPipeline.BuildPlayer(opts);
        if (report.summary.result != BuildResult.Succeeded)
        {
            Debug.LogError("Build failed: " + report.summary.result + " (" + report.summary.totalErrors + " errors)");
            EditorApplication.Exit(1);
        }
        Debug.Log("Build OK -> " + outDir);
        EditorApplication.Exit(0);
    }

    private static string Arg(string name, string fallback)
    {
        string[] a = Environment.GetCommandLineArgs();
        for (int i = 0; i < a.Length - 1; i++) if (a[i] == name) return a[i + 1];
        return fallback;
    }
}

#!/usr/bin/env python3
"""Generate Lanjing.xcodeproj deterministically using only Python's standard library."""
from __future__ import annotations
import argparse
import hashlib
import json
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
PROJECT = ROOT / "Lanjing.xcodeproj"
OBJECTS: dict[str, dict] = {}


def uid(key: str) -> str:
    return hashlib.sha256(("Lanjing/" + key).encode()).hexdigest()[:24].upper()


def obj(key: str, isa: str, **fields) -> str:
    identifier = uid(key)
    if identifier in OBJECTS:
        raise ValueError(f"Duplicate object: {key}")
    OBJECTS[identifier] = {"isa": isa, **fields}
    return identifier


def render(value) -> str:
    if isinstance(value, dict):
        return "{ " + " ".join(f"{render(k)} = {render(v)};" for k, v in value.items()) + " }"
    if isinstance(value, list):
        return "(" + "".join(f"{render(v)}, " for v in value) + ")"
    if isinstance(value, int):
        return str(value)
    return json.dumps(value, ensure_ascii=False)


def discover(directory: str) -> list[str]:
    return sorted(p.relative_to(ROOT).as_posix()
                  for p in (ROOT / directory).rglob("*.swift")
                  if not any(part.startswith(".") for part in p.relative_to(ROOT).parts))


def reference(path: str, kind: str) -> str:
    return obj("file/" + path, "PBXFileReference", lastKnownFileType=kind,
               name=Path(path).name, path=path, sourceTree="<group>")


def phase(key: str, isa: str, files: list[str]) -> str:
    return obj(key, isa, buildActionMask=2147483647, files=files,
               runOnlyForDeploymentPostprocessing=0)


def configurations(owner: str, base: dict, debug=None, release=None) -> str:
    configs = []
    for name, extra in (("Debug", debug), ("Release", release)):
        configs.append(obj(f"config/{owner}/{name}", "XCBuildConfiguration",
                           buildSettings={**base, **(extra or {})}, name=name))
    return obj("configs/" + owner, "XCConfigurationList", buildConfigurations=configs,
               defaultConfigurationIsVisible=0, defaultConfigurationName="Release")


def project_text() -> str:
    OBJECTS.clear()
    app_refs, test_refs, app_files, test_files = [], [], [], []
    ui_refs, ui_files = [], []
    widget_refs, widget_files = [], []
    for directory, refs, files in (("Lanjing", app_refs, app_files),
                                    ("Widget", widget_refs, widget_files),
                                    ("Tests", test_refs, test_files),
                                    ("UITests", ui_refs, ui_files)):
        for path in discover(directory):
            ref = reference(path, "sourcecode.swift")
            refs.append(ref)
            files.append(obj("build/" + path, "PBXBuildFile", fileRef=ref))
    resources = []
    for path, kind in (("Lanjing/Resources/Assets.xcassets", "folder.assetcatalog"),
                       ("Lanjing/Resources/PrivacyInfo.xcprivacy", "text.xml"),
                       ("Lanjing/Resources/Info.plist", "text.plist.xml")):
        ref = reference(path, kind)
        app_refs.append(ref)
        if not path.endswith("/Info.plist"):
            resources.append(obj("build/" + path, "PBXBuildFile", fileRef=ref))
    widget_refs.append(reference("Widget/Info.plist", "text.plist.xml"))
    widget_product = obj("product/LanjingWidget", "PBXFileReference", explicitFileType="wrapper.app-extension",
                         includeInIndex=0, path="LanjingWidget.appex", sourceTree="BUILT_PRODUCTS_DIR")
    app_product = obj("product/Lanjing", "PBXFileReference", explicitFileType="wrapper.application",
                      includeInIndex=0, path="Lanjing.app", sourceTree="BUILT_PRODUCTS_DIR")
    test_product = obj("product/LanjingTests", "PBXFileReference", explicitFileType="wrapper.cfbundle",
                       includeInIndex=0, path="LanjingTests.xctest", sourceTree="BUILT_PRODUCTS_DIR")
    ui_product = obj("product/LanjingUITests", "PBXFileReference", explicitFileType="wrapper.cfbundle",
                     includeInIndex=0, path="LanjingUITests.xctest", sourceTree="BUILT_PRODUCTS_DIR")
    app_group = obj("group/Lanjing", "PBXGroup", children=app_refs, name="Lanjing", sourceTree="<group>")
    test_group = obj("group/Tests", "PBXGroup", children=test_refs, name="Tests", sourceTree="<group>")
    ui_group = obj("group/UITests", "PBXGroup", children=ui_refs, name="UITests", sourceTree="<group>")
    widget_group = obj("group/Widget", "PBXGroup", children=widget_refs, name="Widget", sourceTree="<group>")
    products = obj("group/Products", "PBXGroup", children=[app_product, widget_product, test_product, ui_product],
                   name="Products", sourceTree="<group>")
    root_group = obj("group/root", "PBXGroup", children=[app_group, widget_group, test_group, ui_group, products],
                     sourceTree="<group>")
    common = {
        "CLANG_ENABLE_MODULES": "YES", "CLANG_ENABLE_OBJC_ARC": "YES",
        "GCC_C_LANGUAGE_STANDARD": "gnu17", "SWIFT_VERSION": "5.0",
        "IPHONEOS_DEPLOYMENT_TARGET": "17.0", "SDKROOT": "iphoneos",
        "SUPPORTED_PLATFORMS": "iphoneos iphonesimulator",
        "TARGETED_DEVICE_FAMILY": "1,2", "SUPPORTS_MACCATALYST": "NO",
        "SUPPORTS_MAC_DESIGNED_FOR_IPHONE_IPAD": "NO", "ENABLE_USER_SCRIPT_SANDBOXING": "YES",
        "MARKETING_VERSION": "1.0.0", "CURRENT_PROJECT_VERSION": "2",
        "CODE_SIGNING_ALLOWED": "NO", "CODE_SIGNING_REQUIRED": "NO",
    }
    project_config = configurations("project", common, {
        "DEBUG_INFORMATION_FORMAT": "dwarf", "ENABLE_TESTABILITY": "YES",
        "GCC_OPTIMIZATION_LEVEL": "0", "ONLY_ACTIVE_ARCH": "YES",
        "SWIFT_ACTIVE_COMPILATION_CONDITIONS": "$(inherited) DEBUG",
        "SWIFT_OPTIMIZATION_LEVEL": "-Onone",
    }, {
        "DEBUG_INFORMATION_FORMAT": "dwarf-with-dsym", "SWIFT_COMPILATION_MODE": "wholemodule",
        "SWIFT_OPTIMIZATION_LEVEL": "-O", "VALIDATE_PRODUCT": "YES",
    })
    app_config = configurations("Lanjing", {
        "PRODUCT_NAME": "$(TARGET_NAME)", "PRODUCT_BUNDLE_IDENTIFIER": "io.github.louisvuittonty.lanjing",
        "GENERATE_INFOPLIST_FILE": "NO", "INFOPLIST_FILE": "Lanjing/Resources/Info.plist",
        "ASSETCATALOG_COMPILER_APPICON_NAME": "AppIcon",
        "LD_RUNPATH_SEARCH_PATHS": ["$(inherited)", "@executable_path/Frameworks"],
        "ENABLE_PREVIEWS": "YES",
    })
    widget_config = configurations("LanjingWidget", {
        "PRODUCT_NAME": "$(TARGET_NAME)", "PRODUCT_BUNDLE_IDENTIFIER": "io.github.louisvuittonty.lanjing.widget",
        "GENERATE_INFOPLIST_FILE": "NO", "INFOPLIST_FILE": "Widget/Info.plist",
        "APPLICATION_EXTENSION_API_ONLY": "YES", "SKIP_INSTALL": "YES",
        "LD_RUNPATH_SEARCH_PATHS": ["$(inherited)", "@executable_path/Frameworks", "@executable_path/../../Frameworks"],
    })
    test_config = configurations("LanjingTests", {
        "PRODUCT_NAME": "$(TARGET_NAME)", "PRODUCT_BUNDLE_IDENTIFIER": "io.github.louisvuittonty.lanjing.tests",
        "GENERATE_INFOPLIST_FILE": "YES", "TEST_HOST": "$(BUILT_PRODUCTS_DIR)/Lanjing.app/Lanjing",
        "BUNDLE_LOADER": "$(TEST_HOST)", "SKIP_INSTALL": "YES",
        "LD_RUNPATH_SEARCH_PATHS": ["$(inherited)", "@executable_path/Frameworks", "@loader_path/Frameworks"],
    })
    ui_config = configurations("LanjingUITests", {
        "PRODUCT_NAME": "$(TARGET_NAME)", "PRODUCT_BUNDLE_IDENTIFIER": "io.github.louisvuittonty.lanjing.uitests",
        "GENERATE_INFOPLIST_FILE": "YES", "TEST_TARGET_NAME": "Lanjing", "SKIP_INSTALL": "YES",
        "LD_RUNPATH_SEARCH_PATHS": ["$(inherited)", "@executable_path/Frameworks", "@loader_path/Frameworks"],
    })
    widget_target = obj("target/LanjingWidget", "PBXNativeTarget", buildConfigurationList=widget_config,
        buildPhases=[phase("sources/LanjingWidget", "PBXSourcesBuildPhase", widget_files),
                     phase("frameworks/LanjingWidget", "PBXFrameworksBuildPhase", []),
                     phase("resources/LanjingWidget", "PBXResourcesBuildPhase", [])],
        buildRules=[], dependencies=[], name="LanjingWidget", productName="LanjingWidget",
        productReference=widget_product, productType="com.apple.product-type.app-extension")
    widget_proxy = obj("proxy/LanjingWidget", "PBXContainerItemProxy", containerPortal=uid("project"),
                       proxyType=1, remoteGlobalIDString=widget_target, remoteInfo="LanjingWidget")
    widget_dependency = obj("dependency/LanjingWidget", "PBXTargetDependency", target=widget_target,
                            targetProxy=widget_proxy)
    extension = obj("build/LanjingWidget.appex", "PBXBuildFile", fileRef=widget_product,
                    settings={"ATTRIBUTES": ["RemoveHeadersOnCopy"]})
    embed = obj("embed/LanjingWidget", "PBXCopyFilesBuildPhase", name="Embed App Extensions",
                buildActionMask=2147483647, dstPath="", dstSubfolderSpec=13, files=[extension],
                runOnlyForDeploymentPostprocessing=0)
    app_target = obj("target/Lanjing", "PBXNativeTarget", buildConfigurationList=app_config,
        buildPhases=[phase("sources/Lanjing", "PBXSourcesBuildPhase", app_files),
                     phase("frameworks/Lanjing", "PBXFrameworksBuildPhase", []),
                     phase("resources/Lanjing", "PBXResourcesBuildPhase", resources), embed],
        buildRules=[], dependencies=[widget_dependency], name="Lanjing", productName="Lanjing",
        productReference=app_product, productType="com.apple.product-type.application")
    proxy = obj("proxy/Lanjing", "PBXContainerItemProxy", containerPortal=uid("project"), proxyType=1,
                remoteGlobalIDString=app_target, remoteInfo="Lanjing")
    dependency = obj("dependency/Lanjing", "PBXTargetDependency", target=app_target, targetProxy=proxy)
    test_target = obj("target/LanjingTests", "PBXNativeTarget", buildConfigurationList=test_config,
        buildPhases=[phase("sources/LanjingTests", "PBXSourcesBuildPhase", test_files),
                     phase("frameworks/LanjingTests", "PBXFrameworksBuildPhase", []),
                     phase("resources/LanjingTests", "PBXResourcesBuildPhase", [])],
        buildRules=[], dependencies=[dependency], name="LanjingTests", productName="LanjingTests",
        productReference=test_product, productType="com.apple.product-type.bundle.unit-test")
    ui_target = obj("target/LanjingUITests", "PBXNativeTarget", buildConfigurationList=ui_config,
        buildPhases=[phase("sources/LanjingUITests", "PBXSourcesBuildPhase", ui_files),
                     phase("frameworks/LanjingUITests", "PBXFrameworksBuildPhase", []),
                     phase("resources/LanjingUITests", "PBXResourcesBuildPhase", [])],
        buildRules=[], dependencies=[dependency], name="LanjingUITests", productName="LanjingUITests",
        productReference=ui_product, productType="com.apple.product-type.bundle.ui-testing")
    project = obj("project", "PBXProject", attributes={
        "BuildIndependentTargetsInParallel": "YES", "LastUpgradeCheck": "1600",
        "TargetAttributes": {app_target: {"CreatedOnToolsVersion": "16.0"},
                             widget_target: {"CreatedOnToolsVersion": "26.2"},
                             test_target: {"CreatedOnToolsVersion": "16.0", "TestTargetID": app_target},
                             ui_target: {"CreatedOnToolsVersion": "26.2", "TestTargetID": app_target}},
    }, buildConfigurationList=project_config, compatibilityVersion="Xcode 14.0",
        developmentRegion="zh-Hans", hasScannedForEncodings=0, knownRegions=["zh-Hans", "en", "Base"],
        mainGroup=root_group, productRefGroup=products, projectDirPath="", projectRoot="",
        targets=[app_target, widget_target, test_target, ui_target])
    body = "\n".join(f"\t\t{k} = {render(v)};" for k, v in sorted(OBJECTS.items()))
    return ("// !$*UTF8*$!\n{\n\tarchiveVersion = 1;\n\tclasses = {};\n\tobjectVersion = 56;\n"
            f"\tobjects = {{\n{body}\n\t}};\n\trootObject = {project};\n}}\n")


def scheme_text() -> str:
    scheme = ET.Element("Scheme", LastUpgradeVersion="1600", version="1.7")
    def buildable(parent, target):
        return ET.SubElement(parent, "BuildableReference", BuildableIdentifier="primary",
            BlueprintIdentifier=uid("target/" + target),
            BuildableName="Lanjing.app" if target == "Lanjing" else target + ".xctest",
            BlueprintName=target, ReferencedContainer="container:Lanjing.xcodeproj")
    build = ET.SubElement(scheme, "BuildAction", parallelizeBuildables="YES", buildImplicitDependencies="YES")
    entries = ET.SubElement(build, "BuildActionEntries")
    for target in ("Lanjing", "LanjingTests", "LanjingUITests"):
        value = "YES" if target == "Lanjing" else "NO"
        entry = ET.SubElement(entries, "BuildActionEntry", buildForTesting="YES", buildForRunning=value,
                             buildForProfiling=value, buildForArchiving=value, buildForAnalyzing="YES")
        buildable(entry, target)
    test = ET.SubElement(scheme, "TestAction", buildConfiguration="Debug",
        selectedDebuggerIdentifier="Xcode.DebuggerFoundation.Debugger.LLDB",
        selectedLauncherIdentifier="Xcode.IDEFoundation.Launcher.LLDB", shouldUseLaunchSchemeArgsEnv="YES")
    buildable(ET.SubElement(test, "MacroExpansion"), "Lanjing")
    testables = ET.SubElement(test, "Testables")
    for target in ("LanjingTests", "LanjingUITests"):
        testable = ET.SubElement(testables, "TestableReference", skipped="NO", parallelizable="NO")
        buildable(testable, target)
    launch = ET.SubElement(scheme, "LaunchAction", buildConfiguration="Debug",
        selectedDebuggerIdentifier="Xcode.DebuggerFoundation.Debugger.LLDB",
        selectedLauncherIdentifier="Xcode.IDEFoundation.Launcher.LLDB", launchStyle="0",
        useCustomWorkingDirectory="NO", ignoresPersistentStateOnLaunch="NO", debugServiceExtension="internal",
        debugDocumentVersioning="YES", allowLocationSimulation="YES")
    buildable(ET.SubElement(launch, "BuildableProductRunnable", runnableDebuggingMode="0"), "Lanjing")
    profile = ET.SubElement(scheme, "ProfileAction", buildConfiguration="Release",
        shouldUseLaunchSchemeArgsEnv="YES", savedToolIdentifier="", useCustomWorkingDirectory="NO",
        debugDocumentVersioning="YES")
    buildable(ET.SubElement(profile, "BuildableProductRunnable", runnableDebuggingMode="0"), "Lanjing")
    ET.SubElement(scheme, "AnalyzeAction", buildConfiguration="Debug")
    ET.SubElement(scheme, "ArchiveAction", buildConfiguration="Release", revealArchiveInOrganizer="YES")
    ET.indent(scheme, space="  ")
    return '<?xml version="1.0" encoding="UTF-8"?>\n' + ET.tostring(scheme, encoding="unicode") + "\n"


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Fail if generated files are missing or stale")
    args = parser.parse_args()
    generated = {PROJECT / "project.pbxproj": project_text(),
                 PROJECT / "xcshareddata/xcschemes/Lanjing.xcscheme": scheme_text()}
    stale = []
    for path, content in generated.items():
        if path.exists() and path.read_text(encoding="utf-8") == content:
            continue
        if args.check:
            stale.append(str(path.relative_to(ROOT)))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            temporary = path.with_suffix(path.suffix + ".tmp")
            temporary.write_text(content, encoding="utf-8")
            temporary.replace(path)
    if stale:
        raise SystemExit("Regenerate with python3 scripts/generate_project.py:\n" + "\n".join(stale))
    print(f"Lanjing project: {len(discover('Lanjing'))} app sources, {len(discover('Tests'))} unit-test sources, "
          f"{len(discover('UITests'))} UI-test sources, {len(discover('Widget'))} widget sources; "
          + ("up to date" if args.check else "generated"))


if __name__ == "__main__":
    main()

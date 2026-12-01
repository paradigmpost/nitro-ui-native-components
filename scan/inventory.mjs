// Inventories every component of react-native-nitro-ui: its Nitro spec (props, callbacks, methods), the
// native files behind it, and what in them depends on React Native, the Fabric sizing engine or a presenter.
// Usage: node scan/inventory.mjs <react-native-nitro-ui root> <out dir>
// Writes <out>/inventory.json and prints a Markdown report.
import fs from "node:fs";
import path from "node:path";
import ts from "typescript";

const [root, out] = process.argv.slice(2).map((p) => p && path.resolve(p));
if (!root || !out) throw new Error("usage: node scan/inventory.mjs <react-native-nitro-ui root> <out dir>");
const rel = (f) => path.relative(root, f);
const read = (f) => fs.readFileSync(f, "utf8");
const walk = (dir, test) =>
  !fs.existsSync(dir)
    ? []
    : fs.readdirSync(dir, { withFileTypes: true }).flatMap((e) => {
        const p = path.join(dir, e.name);
        return e.isDirectory() ? walk(p, test) : test(p) ? [p] : [];
      });

// Code with comments removed, so a comment that names an RN class is not counted as a dependency
const stripComments = (src) => src.replace(/\/\*[\s\S]*?\*\//g, "").replace(/(^|[^:"'])\/\/.*$/gm, "$1");
const loc = (src) => src.split("\n").filter((l) => l.trim()).length;

// What a line of native code depends on. Each entry: [label, regex]. Strings are kept, so a
// runtime class lookup such as NSClassFromString("RCTSurfaceTouchHandler") is counted.
const MARKERS = {
  // Nitro 0.37 hands every Android Hybrid View a ThemedReactContext; on NitroUI it is AndroidHost.context
  rnContext: /\bThemedReactContext\b|\bReactContext\b/g,
  rnViewManager: /\b(ViewGroupManager|SimpleViewManager|ReactPackage|ReactViewGroup|ReactViewManager)\b/g,
  rnUiManager: /\b(UIManagerHelper|EventDispatcher|UIManagerModule|ReactNativeFeatureFlags)\b|com\.facebook\.react\.uimanager\.events/g,
  rnRuntimeLookup: /NSClassFromString\("RCT[A-Za-z]+"\)|"RCT[A-Za-z]+"/g,
  rnOther: /\bRCT[A-Z][A-Za-z]+\b|facebook::react::|com\.facebook\.react\.(?!uimanager\.ThemedReactContext)[a-z.]+/g,
  sizingEngine: /\bNitroUiSizing\b|\bsizingInstanceId\b|\bNitroUiDeclaredFallbacks\b|\bnuiSizing(Id|Key)\b|\bsizingPolicy\b/g,
  host: /\bNitroSwiftUIHost\b|\bNitroComposeHost\b|\bNitroUiHost\b/g,
  // Presents a surface: its own window (NitroUiPresentation), the view controller chain (needsContainment
  // = true, a UISheetPresentationController), or a Compose dialog, popup or modal sheet
  presentation: /\bNitroUiPresentation\b|needsContainment = true|\bUISheetPresentationController\b|\bModalBottomSheet\(|\bDialog\(|\bPopup\(|\bDropdownMenuPopup\(/g,
  swiftui: /\bimport SwiftUI\b|\bUIHostingController\b/g,
  compose: /\bandroidx\.compose\b|@Composable/g,
};
function markers(src) {
  const code = stripComments(src);
  const found = {};
  for (const [k, re] of Object.entries(MARKERS)) {
    const n = code.match(re)?.length ?? 0;
    if (n) found[k] = n;
  }
  return found;
}
const sumMarkers = (files) =>
  files.reduce((m, f) => {
    for (const [k, n] of Object.entries(f.markers)) m[k] = (m[k] ?? 0) + n;
    return m;
  }, {});
const fileInfo = (f) => {
  const src = read(f);
  return { path: rel(f), loc: loc(src), markers: markers(src) };
};

// Props, callbacks and methods declared in a component's *.nitro.ts
function parseSpec(file) {
  const sf = ts.createSourceFile(file, read(file), ts.ScriptTarget.Latest, true);
  const views = {};
  const testOnly = (n) => /^nui(Test|Perf)/.test(n);
  ts.forEachChild(sf, (node) => {
    if (!ts.isInterfaceDeclaration(node)) return;
    const m = node.name.text.match(/^(NitroUi\w+?)(Props|Methods)$/);
    if (!m) return;
    const v = (views[m[1]] ??= { props: [], callbacks: [], methods: [], testOnly: [] });
    for (const member of node.members) {
      const name = member.name?.getText(sf);
      if (!name) continue;
      if (testOnly(name)) v.testOnly.push(name);
      else if (ts.isMethodSignature(member)) v.methods.push(name);
      else if (ts.isPropertySignature(member) && member.type && ts.isFunctionTypeNode(member.type)) v.callbacks.push(name);
      else if (ts.isPropertySignature(member)) v.props.push(`${name}: ${member.type?.getText(sf).replace(/\s+/g, " ")}`);
    }
  });
  return views;
}

// The JS wrapper: what it imports from React Native and Nitro
function parseWrapper(dir) {
  const imports = {};
  for (const f of walk(dir, (p) => /\.tsx?$/.test(p) && !/\.(test|perf-test|nitro)\.tsx?$/.test(p))) {
    const sf = ts.createSourceFile(f, read(f), ts.ScriptTarget.Latest, true);
    ts.forEachChild(sf, (node) => {
      if (!ts.isImportDeclaration(node) || node.importClause?.isTypeOnly) return;
      const spec = node.moduleSpecifier.text;
      if (!/^react-native/.test(spec)) return;
      const nb = node.importClause?.namedBindings;
      const names = nb && ts.isNamedImports(nb) ? nb.elements.filter((e) => !e.isTypeOnly).map((e) => e.name.text) : ["*"];
      if (!names.length) return; // only inline type imports
      for (const n of names) (imports[spec] ??= new Set()).add(n);
    });
  }
  return Object.fromEntries(Object.entries(imports).map(([k, v]) => [k, [...v].sort()]));
}

const kotlinDir = path.join(root, "android/src/main/java/com/margelo/nitro/nitroui");
const kotlinFiles = fs.readdirSync(kotlinDir).filter((f) => f.endsWith(".kt"));
const patchNitrogen = read(path.join(root, "scripts/patch-nitrogen.mjs"));
const contentChildren = new Set([...(patchNitrogen.match(/CONTENT_CHILDREN_VIEWS = \[([\s\S]*?)\]/)?.[1] ?? "").matchAll(/'(\w+)'/g)].map((m) => m[1]));
const generated = walk(path.join(root, "nitrogen/generated"), () => true).map((f) => ({ f, src: read(f) }));

const components = [];
for (const name of fs.readdirSync(path.join(root, "src/components")).sort()) {
  const dir = path.join(root, "src/components", name);
  const manifestPath = path.join(dir, "component.json");
  if (!fs.existsSync(manifestPath)) continue;
  const manifest = JSON.parse(read(manifestPath));
  const specs = walk(dir, (p) => p.endsWith(".nitro.ts"));
  const views = Object.assign({}, ...specs.map(parseSpec));
  const ios = walk(path.join(root, "ios/components", name), (p) => /\.(swift|mm?|h)$/.test(p)).map(fileInfo);
  // Kotlin files for this component: HybridNitroUi<Name>*, NitroUi<Name>*, <Name>* (Menu's MenuRows.kt)
  const android = kotlinFiles
    .filter((f) => [`HybridNitroUi${name}`, `NitroUi${name}`, name].some((p) => f.startsWith(p)))
    .map((f) => fileInfo(path.join(kotlinDir, f)));
  const viewNames = Object.keys(views);
  const gen = generated.filter(({ f }) => viewNames.some((v) => path.basename(f).includes(v)));
  const iosM = sumMarkers(ios);
  const androidM = sumMarkers(android);
  // Whether the SwiftUI content lives in the same file as the Nitro 0.37 Hybrid View class
  const iosSources = ios.map((f) => read(path.join(root, f.path)));
  const contentFiles = iosSources.filter((src) => /:\s*NitroUIContent\b/.test(src)).length;
  const contentWithHybrid = iosSources.filter((src) => /:\s*NitroUIContent\b/.test(src) && /class HybridNitroUi\w+/.test(src)).length;
  const hasChildren = viewNames.some((v) => contentChildren.has(`Hybrid${v}`)) || !!manifest.androidViewManager;
  components.push({
    name,
    hybridViews: viewNames,
    sizing: manifest.sizing ?? null,
    hostable: !!manifest.hostable,
    hasChildren,
    androidViewManager: manifest.androidViewManager ?? null,
    views,
    wrapperImports: parseWrapper(dir),
    ios: { files: ios, loc: ios.reduce((s, f) => s + f.loc, 0), markers: iosM },
    android: { files: android, loc: android.reduce((s, f) => s + f.loc, 0), markers: androidM },
    swiftUIContent: { files: contentFiles, sharedWithHybridView: contentWithHybrid },
    generated: { files: gen.length, loc: gen.reduce((s, g) => s + loc(g.src), 0) },
  });
}

// Shared code every component sits on
const core = {
  ios: walk(path.join(root, "ios/core"), (p) => /\.(swift|mm?|h)$/.test(p)).map(fileInfo),
  android: walk(path.join(kotlinDir, "core"), (p) => p.endsWith(".kt")).map(fileInfo),
  cpp: walk(path.join(root, "cpp"), (p) => /\.(cpp|hpp|h)$/.test(p)).map(fileInfo),
  androidShared: kotlinFiles.filter((f) => !components.some((c) => c.android.files.some((x) => path.basename(x.path) === f))).map((f) => fileInfo(path.join(kotlinDir, f))),
  patchNitrogenLoc: loc(patchNitrogen),
};

// What each component needs on NitroUI. Every Hybrid View needs its spec rewritten for Nitro 1.0
// (a class extending nitro-ui-renderer's View) and a registerView() wrapper, so that is not listed.
function needs(c) {
  const n = [];
  if (c.sizing) n.push(`measure (${c.sizing})`);
  if (c.hasChildren) n.push("hosts children");
  if (c.ios.markers.presentation || c.android.markers.presentation) n.push("presents");
  if (c.ios.markers.rnRuntimeLookup || c.ios.markers.rnOther) n.push("iOS RN code");
  if (c.android.markers.rnViewManager || c.android.markers.rnUiManager || c.android.markers.rnOther) n.push("Android RN code");
  return n;
}
function effort(c) {
  const n = needs(c);
  const hard = n.filter((x) => x === "hosts children" || x.endsWith("RN code")).length;
  if (hard >= 2) return "L";
  if (hard === 1 || n.includes("presents")) return "M";
  return "S";
}
for (const c of components) (c.needs = needs(c)), (c.effort = effort(c));

fs.mkdirSync(out, { recursive: true });
fs.writeFileSync(path.join(out, "inventory.json"), JSON.stringify({ components, core }, null, 1));

// ---- Report ----
const lines = [];
const p = (s = "") => lines.push(s);
const total = (xs, k) => xs.reduce((s, x) => s + x[k], 0);
const coreLoc = (xs) => xs.reduce((s, f) => s + f.loc, 0);
p(`${components.length} components, ${components.reduce((s, c) => s + c.hybridViews.length, 0)} Hybrid Views.`);
p(`Component native code: ${total(components.map((c) => c.ios), "loc")} lines of Swift, ${total(components.map((c) => c.android), "loc")} lines of Kotlin.`);
p(`Shared code: iOS core ${coreLoc(core.ios)}, Android core ${coreLoc(core.android)} (+${coreLoc(core.androidShared)} in other shared Kotlin), C++ ${coreLoc(core.cpp)}, patch-nitrogen.mjs ${core.patchNitrogenLoc}.`);
const withContent = components.filter((c) => c.swiftUIContent.files);
p(`SwiftUI content: ${withContent.length} components declare a NitroUIContent view; in ${withContent.filter((c) => c.swiftUIContent.sharedWithHybridView).length} it shares a file with the Nitro 0.37 Hybrid View class.`);
p(`Generated Nitrogen code for the views: ${total(components.map((c) => c.generated), "files")} files, ${total(components.map((c) => c.generated), "loc")} lines (regenerated, not ported).`);
p();
p(`| Component | Views | Props | Callbacks | Methods | Swift | Kotlin | Sizing | Needs on NitroUI | Effort |`);
p(`|---|---|---|---|---|---|---|---|---|---|`);
for (const c of components) {
  const v = Object.values(c.views);
  const s = (k) => v.reduce((n, x) => n + x[k].length, 0);
  p(`| ${c.name} | ${c.hybridViews.length} | ${s("props")} | ${s("callbacks")} | ${s("methods")} | ${c.ios.loc} | ${c.android.loc} | ${c.sizing ?? "box"} | ${c.needs.join(", ") || "wrapper only"} | ${c.effort} |`);
}
p();
p(`Native references by kind, comments excluded (component files / shared core):`);
p();
p(`| Kind | iOS components | Android components | iOS core | Android core | C++ |`);
p(`|---|---|---|---|---|---|`);
const sm = (files) => sumMarkers(files);
const coreM = { ios: sm(core.ios), android: sm([...core.android, ...core.androidShared]), cpp: sm(core.cpp) };
for (const k of Object.keys(MARKERS)) {
  const ic = components.reduce((s, c) => s + (c.ios.markers[k] ?? 0), 0);
  const ac = components.reduce((s, c) => s + (c.android.markers[k] ?? 0), 0);
  p(`| ${k} | ${ic} | ${ac} | ${coreM.ios[k] ?? 0} | ${coreM.android[k] ?? 0} | ${coreM.cpp[k] ?? 0} |`);
}
p();
p(`iOS runtime lookups of React Native classes:`);
p();
for (const c of components) for (const f of c.ios.files) {
  const hits = [...new Set(stripComments(read(path.join(root, f.path))).match(MARKERS.rnRuntimeLookup) ?? [])];
  if (hits.length) p(`- ${c.name} (${path.basename(f.path)}): ${hits.join(", ")}`);
}
for (const f of core.ios) {
  const hits = [...new Set(stripComments(read(path.join(root, f.path))).match(MARKERS.rnRuntimeLookup) ?? [])];
  if (hits.length) p(`- core (${path.basename(f.path)}): ${hits.join(", ")}`);
}
p();
p(`JS wrappers import from React Native packages:`);
p();
const wrapperImports = {};
for (const c of components) for (const [m, names] of Object.entries(c.wrapperImports)) for (const n of names) (wrapperImports[`${m}: ${n}`] ??= []).push(c.name);
for (const [k, cs] of Object.entries(wrapperImports).sort((a, b) => b[1].length - a[1].length)) p(`- \`${k}\`: ${cs.length} (${cs.slice(0, 5).join(", ")}${cs.length > 5 ? ", …" : ""})`);
console.log(lines.join("\n"));

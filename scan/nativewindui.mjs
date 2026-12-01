// Finds where NativewindUI uses a package that a react-native-nitro-ui component could replace, the props
// and calls it passes, and which of those props the react-native-nitro-ui wrapper has under the same name.
// Usage: node scan/nativewindui.mjs <nativewindui root> <react-native-nitro-ui root> <out dir>
// Writes <out>/nativewindui.json and prints a Markdown report.
import fs from "node:fs";
import path from "node:path";
import ts from "typescript";

const [nwui, rnnu, out] = process.argv.slice(2).map((p) => p && path.resolve(p));
if (!nwui || !rnnu || !out) throw new Error("usage: node scan/nativewindui.mjs <nativewindui root> <react-native-nitro-ui root> <out dir>");
const read = (f) => fs.readFileSync(f, "utf8");
const walk = (dir, test) =>
  !fs.existsSync(dir)
    ? []
    : fs.readdirSync(dir, { withFileTypes: true }).flatMap((e) => {
        const p = path.join(dir, e.name);
        if (e.isDirectory()) return e.name === "node_modules" || e.name === "snippets" ? [] : walk(p, test);
        return test(p) ? [p] : [];
      });

// [module, imported name or "*"] -> react-native-nitro-ui component. "*" matches any name from the module.
const MAP = [
  ["react-native", "Switch", "Switch"],
  ["react-native", "ActivityIndicator", "Progress"],
  ["react-native", "Alert", "Dialog"],
  ["react-native", "TextInput", "TextField"],
  ["@expo/ui/swift-ui", "ContextMenu", "ContextMenu"],
  ["@expo/ui/swift-ui", "Menu", "Menu"],
  ["@expo/ui/swift-ui", "Button", "Menu"],
  ["@expo/ui/swift-ui", "Toggle", "Menu"],
  ["@expo/ui/swift-ui", "Section", "Menu"],
  ["@react-native-community/datetimepicker", "*", "DatePicker"],
  ["@react-native-community/slider", "*", "Slider"],
  ["@react-native-picker/picker", "*", "Picker"],
  ["@react-native-segmented-control/segmented-control", "*", "SegmentedControl"],
  ["@expo/react-native-action-sheet", "useActionSheet", "Dialog"],
  ["@gorhom/bottom-sheet", "*", "BottomSheet"],
  ["@rn-primitives/checkbox", "*", "Checkbox"],
  ["@rn-primitives/context-menu", "*", "ContextMenu"],
  ["@rn-primitives/dropdown-menu", "*", "Menu"],
  ["@rn-primitives/alert-dialog", "*", "Dialog"],
];
const target = (module, name) => MAP.find(([m, n]) => m === module && (n === "*" || n === name))?.[2];

// The public props of a react-native-nitro-ui component: members of exported *Props interfaces in its .tsx files
function wrapperProps(component) {
  const dir = path.join(rnnu, "src/components", component);
  const props = new Set();
  for (const f of walk(dir, (p) => p.endsWith(".tsx") && !/\.(test|perf-test)\.tsx$/.test(p))) {
    const sf = ts.createSourceFile(f, read(f), ts.ScriptTarget.Latest, true);
    ts.forEachChild(sf, (node) => {
      if (ts.isInterfaceDeclaration(node) && /Props$/.test(node.name.text))
        for (const m of node.members) if (m.name) props.add(m.name.getText(sf));
    });
  }
  return props;
}

const files = [
  ...walk(path.join(nwui, "apps/playground"), (p) => /\.(tsx?|jsx?)$/.test(p)),
  ...walk(path.join(nwui, "packages/core/src"), (p) => /\.(tsx?|jsx?)$/.test(p)),
];
const uses = {}; // component -> { files, jsx: {tag: n}, props: {name: n}, calls: {call: n}, callKeys: {key: n} }
for (const f of files) {
  const sf = ts.createSourceFile(f, read(f), ts.ScriptTarget.Latest, true, f.endsWith("x") ? ts.ScriptKind.TSX : ts.ScriptKind.TS);
  const locals = new Map(); // local name -> [module, imported]
  ts.forEachChild(sf, (node) => {
    if (!ts.isImportDeclaration(node) || node.importClause?.isTypeOnly) return;
    const m = node.moduleSpecifier.text;
    const c = node.importClause;
    if (c?.name) locals.set(c.name.text, [m, "default"]);
    const nb = c?.namedBindings;
    if (nb && ts.isNamespaceImport(nb)) locals.set(nb.name.text, [m, "*"]);
    if (nb && ts.isNamedImports(nb)) for (const e of nb.elements) if (!e.isTypeOnly) locals.set(e.name.text, [m, (e.propertyName ?? e.name).text]);
  });
  const rel = path.relative(nwui, f);
  const entry = (local) => {
    const [m, n] = locals.get(local) ?? [];
    const comp = m && target(m, n);
    if (!comp) return null;
    const u = (uses[comp] ??= { files: new Set(), sources: new Set(), jsx: {}, props: {}, calls: {}, callKeys: {} });
    u.files.add(rel);
    u.sources.add(`${m} ${n}`);
    return u;
  };
  const visit = (node) => {
    if (ts.isJsxOpeningElement(node) || ts.isJsxSelfClosingElement(node)) {
      const tag = node.tagName.getText(sf);
      const u = entry(tag.split(".")[0]);
      if (u) {
        u.jsx[tag] = (u.jsx[tag] ?? 0) + 1;
        for (const a of node.attributes.properties) if (ts.isJsxAttribute(a)) u.props[a.name.getText(sf)] = (u.props[a.name.getText(sf)] ?? 0) + 1;
      }
    }
    // Alert.alert({...}), DateTimePickerAndroid.open({...}), showActionSheetWithOptions({...})
    if (ts.isCallExpression(node)) {
      const callee = node.expression;
      const base = ts.isPropertyAccessExpression(callee) ? callee.expression.getText(sf) : ts.isIdentifier(callee) ? callee.text : null;
      const u = base && !ts.isJsxElement(node.parent) ? entry(base) : null;
      if (u && ts.isPropertyAccessExpression(callee)) {
        const call = callee.getText(sf);
        u.calls[call] = (u.calls[call] ?? 0) + 1;
        for (const arg of node.arguments)
          if (ts.isObjectLiteralExpression(arg)) for (const p of arg.properties) if (p.name) u.callKeys[p.name.getText(sf)] = (u.callKeys[p.name.getText(sf)] ?? 0) + 1;
      }
    }
    // useActionSheet() returns showActionSheetWithOptions; count its calls and option keys
    if (ts.isCallExpression(node) && ts.isIdentifier(node.expression) && node.expression.text === "showActionSheetWithOptions" && locals.has("useActionSheet")) {
      const u = entry("useActionSheet");
      u.calls.showActionSheetWithOptions = (u.calls.showActionSheetWithOptions ?? 0) + 1;
      const arg = node.arguments[0];
      if (arg && ts.isObjectLiteralExpression(arg)) for (const p of arg.properties) if (p.name) u.callKeys[p.name.getText(sf)] = (u.callKeys[p.name.getText(sf)] ?? 0) + 1;
    }
    ts.forEachChild(node, visit);
  };
  visit(sf);
}

const result = {};
for (const [comp, u] of Object.entries(uses)) {
  const have = wrapperProps(comp);
  const props = Object.entries(u.props).sort((a, b) => b[1] - a[1]);
  result[comp] = {
    files: [...u.files].sort(),
    sources: [...u.sources].sort(),
    jsx: u.jsx,
    calls: u.calls,
    callKeys: u.callKeys,
    propsSameName: props.filter(([p]) => have.has(p)).map(([p, n]) => `${p}×${n}`),
    propsOtherName: props.filter(([p]) => !have.has(p)).map(([p, n]) => `${p}×${n}`),
  };
}
fs.mkdirSync(out, { recursive: true });
fs.writeFileSync(path.join(out, "nativewindui.json"), JSON.stringify(result, null, 1));

const lines = [];
const p = (s = "") => lines.push(s);
p(`${files.length} source files scanned under apps/playground and packages/core/src (snippets excluded).`);
p();
p(`| react-native-nitro-ui | Replaces | Files | JSX elements | Calls |`);
p(`|---|---|---|---|---|`);
for (const [comp, r] of Object.entries(result).sort((a, b) => b[1].files.length - a[1].files.length)) {
  const jsx = Object.values(r.jsx).reduce((s, n) => s + n, 0);
  const calls = Object.entries(r.calls).map(([c, n]) => `${c}×${n}`).join(", ");
  p(`| ${comp} | ${r.sources.map((s) => `\`${s}\``).join(", ")} | ${r.files.length} | ${jsx} | ${calls || "—"} |`);
}
p();
p(`Props NativewindUI passes, split by whether the react-native-nitro-ui wrapper has a prop of the same name (a different name is not necessarily missing):`);
p();
for (const [comp, r] of Object.entries(result)) {
  p(`- **${comp}**: same name: ${r.propsSameName.join(" ") || "none"}; other: ${r.propsOtherName.join(" ") || "none"}${Object.keys(r.callKeys).length ? `; call options: ${Object.entries(r.callKeys).map(([k, n]) => `${k}×${n}`).join(" ")}` : ""}`);
}
console.log(lines.join("\n"));

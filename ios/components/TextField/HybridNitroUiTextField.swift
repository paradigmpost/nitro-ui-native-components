// The TextField component: a UIKit `UITextField` (a `UITextView` when `multiline`) hosted through a
// `UIViewRepresentable`, because SwiftUI's own `TextField` cannot report an open composition.

import NitroModules
import SwiftUI
import UIKit

// MARK: - Model
// The model and content are in `shared/apple/components/TextField/TextFieldContent.swift`.

final class HybridNitroUiTextField: HybridNitroUiTextFieldSpec, RecyclableView, NitroUiTextOwner {
  private let host: NitroSwiftUIHost<TextFieldContent>

  private static let sizingComponentName = "NitroUiTextField"

  /// The declared fallback: one line of the body font, the height a single-line
  /// field always measures at the default text size (22 pt on iOS 15 through 27),
  /// and the width a field gets under a parent that does not give it one (a row
  /// with no `flex`), where `fillWidth` draws the declared width.
  private static let declaresFallback: Bool = {
    NitroUiSizing.setFallback(sizingComponentName, 200.0, 22.0, NitroUiSizingPolicy.fillWidth.rawValue)
    return true
  }()

  static func declareFallback() {
    _ = Self.declaresFallback
  }

  /// The snapshot `nuiTestState()` answers from. Written on main, read on JS.
  private let stateLock = NSLock()
  private var stateSnapshot = NitroUiTextFieldTestState(
    text: "", focused: false, composing: false, nativeEvents: 0, jsEvents: 0, lastWrite: "none",
    editable: true, multiline: false, secure: false, keyboardType: "default", returnKeyType: "default",
    autoCapitalize: "sentences", autoCorrect: true, maxLength: -1, placeholder: "",
    accessibilityLabel: "", caret: -1, suggestions: "unknown")

  override init() throws {
    host = NitroSwiftUIHost(model: TextFieldModel())
    try super.init()
    // A field presents nothing of its own.
    host.needsContainment = false
    host.wantsContentSize = true
    // Height is the field's (one line, or its text at its width); width is the box.
    host.sizingPolicy = .fillWidth
    Self.declareFallback()
    model.owner = self
  }

  var view: NitroSwiftUIHost<TextFieldContent> {
    return host
  }

  private var model: TextFieldModel {
    return host.model
  }

  // MARK: - Props
  // Setters only store and mark dirty; everything is applied in `afterUpdate()`.

  var value: Variant_NullType_String {
    get {
      guard let js = model.state.js else { return .first(.null) }
      return .second(js.string)
    }
    set { model.state.js = newValue.asType(String.self).map(NitroUiText.init) }
  }

  var defaultValue: Variant_NullType_String {
    get { model.defaultValue.map { .second($0) } ?? .first(.null) }
    set {
      model.defaultValue = newValue.asType(String.self)
      guard model.state.js == nil, !model.didApplyDefault, let initial = model.defaultValue else {
        return
      }
      model.didApplyDefault = true
      let text = NitroUiText(initial)
      guard text != model.state.displayed else { return }
      model.state.displayed = text
      host.markDirty()
      host.noteContentSizeMayHaveChanged()
    }
  }

  var mostRecentEventCount: Double {
    get { Double(model.state.jsEvents) }
    set { model.state.jsEvents = Int(newValue) }
  }

  var placeholder: Variant_NullType_String {
    get { model.placeholder.map { .second($0) } ?? .first(.null) }
    set {
      let next = newValue.asType(String.self)
      guard next != model.placeholder else { return }
      model.placeholder = next
      host.markDirty()
    }
  }

  var multiline: Bool {
    get { model.multiline }
    set {
      guard newValue != model.multiline else { return }
      model.multiline = newValue
      host.markDirty()
      // Another control, so another size.
      host.noteContentSizeMayHaveChanged()
    }
  }

  var keyboardType: String {
    get { model.keyboardType }
    set {
      guard newValue != model.keyboardType else { return }
      model.keyboardType = newValue
      host.markDirty()
    }
  }

  var autoCapitalize: String {
    get { model.autoCapitalize }
    set {
      guard newValue != model.autoCapitalize else { return }
      model.autoCapitalize = newValue
      host.markDirty()
    }
  }

  var autoCorrect: Bool {
    get { model.autoCorrect }
    set {
      guard newValue != model.autoCorrect else { return }
      model.autoCorrect = newValue
      host.markDirty()
    }
  }

  var secureTextEntry: Bool {
    get { model.secureTextEntry }
    set {
      guard newValue != model.secureTextEntry else { return }
      model.secureTextEntry = newValue
      host.markDirty()
    }
  }

  var maxLength: Variant_NullType_Double {
    get { model.maxLength.map { .second(Double($0)) } ?? .first(.null) }
    set {
      // Read only by the control's edit callbacks; nothing to render.
      model.maxLength = newValue.asType(Double.self).flatMap { $0.isFinite ? Int($0) : nil }
      // A different limit says the last cut should have kept something else.
      discardOwedCaret()
    }
  }

  var returnKeyType: String {
    get { model.returnKeyType }
    set {
      guard newValue != model.returnKeyType else { return }
      model.returnKeyType = newValue
      host.markDirty()
    }
  }

  var editable: Bool {
    get { model.editable }
    set {
      guard newValue != model.editable else { return }
      model.editable = newValue
      host.markDirty()
    }
  }

  var testID: Variant_NullType_String {
    get { .first(.null) }
    set {
      // Nothing to apply: RN already puts `testID` on the component view as
      // `accessibilityIdentifier`, and a second copy on the control would make a testID query match
      // twice.
      _ = newValue
    }
  }

  var accessibilityLabel: Variant_NullType_String {
    get { model.accessibilityLabel.map { .second($0) } ?? .first(.null) }
    set {
      let next = newValue.asType(String.self)
      guard next != model.accessibilityLabel else { return }
      model.accessibilityLabel = next
      host.markDirty()
    }
  }

  var nuiPerfId: Variant_NullType_Double {
    get {
      guard host.perfInstanceId >= 0 else { return .first(.null) }
      return .second(Double(host.perfInstanceId))
    }
    set { host.perfInstanceId = newValue.asType(Double.self).map { Int32($0) } ?? nitroUiPerfNoInstance }
  }

  var nuiSizingKey: String {
    get { model.sizingKey }
    set {
      guard newValue != model.sizingKey else { return }
      model.sizingKey = newValue
      // Single-line and multi-line are two configurations.
      host.noteSizingKeyChanged()
    }
  }

  var nuiSizingId: Double {
    get { Double(host.sizingInstanceId) }
    set { host.sizingInstanceId = Int64(newValue) }
  }

  private var onValueChangeCallback: (any Callback<(String, Double), Void>)?
  var onValueChange: (any Callback<(String, Double), Void>)? {
    get { onValueChangeCallback }
    set {
      onValueChangeCallback = newValue
      model.onChange = nitroUiFunction(newValue)
    }
  }

  private var onFocusChangeCallback: (any Callback<(Bool), Void>)?
  var onFocusChange: (any Callback<(Bool), Void>)? {
    get { onFocusChangeCallback }
    set {
      onFocusChangeCallback = newValue
      model.onFocusChange = nitroUiFunction(newValue)
    }
  }

  private var onSubmitEditingCallback: (any Callback<(String), Void>)?
  var onSubmitEditing: (any Callback<(String), Void>)? {
    get { onSubmitEditingCallback }
    set {
      onSubmitEditingCallback = newValue
      model.onSubmit = nitroUiFunction(newValue)
    }
  }

  // MARK: - NitroUiTextOwner

  var nuiTextModel: TextFieldModel { model }

  func nuiMarkTextDirty(sizeMayChange: Bool) {
    host.markDirty()
    if sizeMayChange { host.noteContentSizeMayHaveChanged() }
  }

  /// Auto-grow: the text is another number of lines, so the cached content size is
  /// wrong and nothing else will notice.
  func nuiInvalidateTextSize() {
    host.invalidateContentSize()
  }

  // MARK: - Lifecycle

  func afterUpdate() {
    applyWrite()
    syncText()
    host.commit()
    publishState()
  }

  func prepareForRecycle() {
    // A pooled field must not keep the keyboard or report a blur to its next owner. Callbacks go
    // first, because resigning commits open marked text as an edit.
    model.onFocusChange = nil
    model.onChange = nil
    model.onSubmit = nil
    if let control = model.control, control.isFirstResponder {
      _ = control.resignFirstResponder()
    }
    model.state = NitroUiControlledValue<NitroUiText>(displayed: NitroUiText(""))
    model.defaultValue = nil
    model.didApplyDefault = false
    model.placeholder = nil
    model.multiline = false
    model.keyboardType = "default"
    model.autoCapitalize = "sentences"
    model.autoCorrect = true
    model.secureTextEntry = false
    model.maxLength = nil
    model.returnKeyType = "default"
    model.editable = true
    model.accessibilityLabel = nil
    model.sizingKey = ""
    model.lastWrite = "none"
    model.focused = false
    model.focusWhenReady = false
    model.wasComposing = false
    model.owedCaret = nil
    model.markedStart = nil
    // The control outlives the mount, so its text is reset with the model's.
    syncText()
    host.prepareForRecycle()
    publishState()
  }

  func onDropView() {
    model.onChange = nil
    model.onFocusChange = nil
    model.onSubmit = nil
    model.focusWhenReady = false
    host.drop()
  }

  // MARK: - From the control

  func focusMoved(_ focused: Bool) {
    nitroUiAssertMainThread()
    guard model.focused != focused else { return }
    model.focused = focused
    discardOwedCaret()
    publishState()
    model.onFocusChange?(focused)
  }

  func submitted(_ text: String) {
    model.onSubmit?(text)
  }

  /// Snapshot what the harness reads. Main thread; the read is lock-guarded.
  func publishState() {
    nitroUiAssertMainThread()
    let control = model.control
    let snapshot = NitroUiTextFieldTestState(
      text: control?.nuiText ?? model.state.displayed.string,
      focused: control?.isFirstResponder ?? false,
      composing: control?.nuiComposing ?? false,
      nativeEvents: Double(model.state.nativeEvents),
      jsEvents: Double(model.state.jsEvents),
      lastWrite: model.lastWrite,
      editable: model.editable,
      multiline: control is NitroUiMultiLineField,
      secure: (control as? UITextField)?.isSecureTextEntry ?? false,
      keyboardType: model.keyboardType,
      returnKeyType: model.returnKeyType,
      autoCapitalize: model.autoCapitalize,
      autoCorrect: model.autoCorrect,
      maxLength: Double(model.maxLength ?? -1),
      placeholder: model.placeholder ?? "",
      accessibilityLabel: control?.accessibilityLabel ?? "",
      caret: Double(control?.nuiCaret ?? -1),
      suggestions: (control?.nuiSuggestionsOffered ?? true) ? "offered" : "refused")
    stateLock.lock()
    stateSnapshot = snapshot
    stateLock.unlock()
  }

  // MARK: - Methods

  /// A cached size: this can be called from the JS thread and must not touch SwiftUI.
  func measureContent() throws -> NitroUiSize {
    guard let size = host.contentSize else {
      return NitroUiSize(width: 0, height: 0)
    }
    return NitroUiSize(width: Double(size.width), height: Double(size.height))
  }

  func focus() throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, self.model.editable else { return }
      guard let control = self.model.control, control.window != nil else {
        // Not built or not on screen yet: the control takes focus when it gets a
        // window (`didMoveToWindow`).
        self.model.focusWhenReady = true
        return
      }
      _ = control.becomeFirstResponder()
    }
  }

  func blur() throws {
    DispatchQueue.main.async { [weak self] in
      guard let self else { return }
      self.model.focusWhenReady = false
      if let control = self.model.control, control.isFirstResponder {
        _ = control.resignFirstResponder()
      }
    }
  }

  func nuiTestState() throws -> NitroUiTextFieldTestState {
    stateLock.lock()
    defer { stateLock.unlock() }
    return stateSnapshot
  }

  func nuiTestCancelMarkedText() throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, let control = self.model.control, control.isFirstResponder else { return }
      control.nuiSetMarkedText("\u{18}")
      self.publishState()
    }
  }

  func nuiTestPaste(text: String, at: Double) throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, let field = self.model.control as? NitroUiSingleLineField, field.isFirstResponder
      else { return }
      UIPasteboard.general.string = text
      if let caret = field.position(from: field.beginningOfDocument, offset: Int(at)) {
        field.selectedTextRange = field.textRange(from: caret, to: caret)
      }
      field.paste(nil)
      self.publishState()
    }
  }

  func nuiTestSetMarkedText(text: String) throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, let control = self.model.control, control.isFirstResponder else { return }
      control.nuiSetMarkedText(text)
      self.publishState()
    }
  }

  func nuiTestLifetimeReport() throws -> String {
    return host.lifetimeReport()
  }
}

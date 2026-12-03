// The TextField in NitroUI: react-native-nitro-ui's UIKit field (`TextFieldContent`, shared) in a
// NitroUI view. The editing rules are in `shared/apple/components/TextField/NitroUiTextEditing.swift`.

import NitroLayout
import NitroModules
import NitroUIRenderer
import SwiftUI
import UIKit

final class HybridNativeTextField: HybridNativeTextFieldSpec, NitroUiTextOwner {
  typealias AllowedChildrenType = Never

  let view = NitroControlHost<TextFieldContent>(model: TextFieldModel())
  let layoutNode = LayoutNode()
  var parentReference: (any HybridViewSpec)?
  var gestureRecognizers: [any HybridGestureRecognizerSpec] = []
  private var measureContext: NitroControlMeasure?
  private var isDirty = true

  override init() throws {
    try super.init()
    // The field fills its width; its height is one line, or its text at that width.
    view.sizing = .fillWidth
    // A field presents nothing of its own.
    view.needsContainment = false
    let host = view
    measureContext = NitroControlMeasure(node: layoutNode) { width, widthMode, height, heightMode in
      host.measure(width: width, widthMode: widthMode, height: height, heightMode: heightMode)
    }
    let node = layoutNode.ref
    view.markLayoutDirty = { NLMarkDirty(node) }
    model.owner = self
  }

  private var model: TextFieldModel { view.model }

  // MARK: - Props

  var value: String? {
    get { model.state.js?.string }
    set { model.state.js = newValue.map(NitroUiText.init) }
  }

  var defaultValue: String? {
    get { model.defaultValue }
    set {
      model.defaultValue = newValue
      guard model.state.js == nil, !model.didApplyDefault, let initial = newValue else { return }
      model.didApplyDefault = true
      let text = NitroUiText(initial)
      guard text != model.state.displayed else { return }
      model.state.displayed = text
      nuiMarkTextDirty(sizeMayChange: true)
    }
  }

  var mostRecentEventCount: Double {
    get { Double(model.state.jsEvents) }
    set { model.state.jsEvents = Int(newValue) }
  }

  var placeholder: String? {
    get { model.placeholder }
    set {
      guard newValue != model.placeholder else { return }
      model.placeholder = newValue
      isDirty = true
    }
  }

  var multiline: Bool {
    get { model.multiline }
    set {
      guard newValue != model.multiline else { return }
      model.multiline = newValue
      // Another control, so another size.
      nuiMarkTextDirty(sizeMayChange: true)
    }
  }

  var keyboardType: String {
    get { model.keyboardType }
    set {
      guard newValue != model.keyboardType else { return }
      model.keyboardType = newValue
      isDirty = true
    }
  }

  var autoCapitalize: String {
    get { model.autoCapitalize }
    set {
      guard newValue != model.autoCapitalize else { return }
      model.autoCapitalize = newValue
      isDirty = true
    }
  }

  var autoCorrect: Bool {
    get { model.autoCorrect }
    set {
      guard newValue != model.autoCorrect else { return }
      model.autoCorrect = newValue
      isDirty = true
    }
  }

  var secureTextEntry: Bool {
    get { model.secureTextEntry }
    set {
      guard newValue != model.secureTextEntry else { return }
      model.secureTextEntry = newValue
      isDirty = true
    }
  }

  var maxLength: Double? {
    get { model.maxLength.map(Double.init) }
    set {
      // Read only by the control's edit callbacks; nothing to render.
      model.maxLength = newValue.flatMap { $0.isFinite ? Int($0) : nil }
      discardOwedCaret()
    }
  }

  var returnKeyType: String {
    get { model.returnKeyType }
    set {
      guard newValue != model.returnKeyType else { return }
      model.returnKeyType = newValue
      isDirty = true
    }
  }

  var editable: Bool {
    get { model.editable }
    set {
      guard newValue != model.editable else { return }
      model.editable = newValue
      isDirty = true
    }
  }

  var accessibilityLabel: String? {
    get { model.accessibilityLabel }
    set {
      guard newValue != model.accessibilityLabel else { return }
      model.accessibilityLabel = newValue
      isDirty = true
    }
  }

  // MARK: Look and autofill

  private var textRGBA: Double?
  var textColor: Double? {
    get { textRGBA }
    set {
      guard newValue != textRGBA else { return }
      textRGBA = newValue
      model.textColor = newValue.map { UIColor(rgba: UInt32($0)) }
      isDirty = true
    }
  }

  private var placeholderRGBA: Double?
  var placeholderTextColor: Double? {
    get { placeholderRGBA }
    set {
      guard newValue != placeholderRGBA else { return }
      placeholderRGBA = newValue
      model.placeholderColor = newValue.map { UIColor(rgba: UInt32($0)) }
      isDirty = true
    }
  }

  var fontSize: Double? {
    get { model.fontSize.map(Double.init) }
    set {
      let next = newValue.flatMap { $0.isFinite && $0 > 0 ? CGFloat($0) : nil }
      guard next != model.fontSize else { return }
      model.fontSize = next
      // Another font, so another line height.
      nuiMarkTextDirty(sizeMayChange: true)
    }
  }

  var fontWeight: String? {
    get { model.fontWeight }
    set {
      guard newValue != model.fontWeight else { return }
      model.fontWeight = newValue
      nuiMarkTextDirty(sizeMayChange: true)
    }
  }

  var textAlign: String? {
    get { model.textAlign }
    set {
      guard newValue != model.textAlign else { return }
      model.textAlign = newValue
      isDirty = true
    }
  }

  var textContentType: String? {
    get { model.contentType }
    set {
      guard newValue != model.contentType else { return }
      model.contentType = newValue
      isDirty = true
    }
  }

  /// Android's autofill name; iOS takes `textContentType` (the JS side translates between them).
  var autoComplete: String?

  var submitBehavior: String {
    get { model.submitBehavior ?? "blurAndSubmit" }
    set {
      guard newValue != model.submitBehavior else { return }
      model.submitBehavior = newValue
      isDirty = true
    }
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

  var onNativeSizeChange: (any Callback<(), Void>)? {
    didSet {
      let callback = onNativeSizeChange
      view.onSizeChange = callback.map { callback in { callback.callAndForget(()) } }
    }
  }

  // MARK: - NitroUiTextOwner

  var nuiTextModel: TextFieldModel { model }

  func nuiMarkTextDirty(sizeMayChange: Bool) {
    isDirty = true
    if sizeMayChange { view.noteSizeMayHaveChanged() }
  }

  /// The text is another number of lines between commits: ask JS for a layout.
  func nuiInvalidateTextSize() {
    view.requestRelayout()
  }

  func focusMoved(_ focused: Bool) {
    nitroUiAssertMainThread()
    guard model.focused != focused else { return }
    model.focused = focused
    discardOwedCaret()
    model.onFocusChange?(focused)
  }

  func submitted(_ text: String) {
    model.onSubmit?(text)
  }

  /// react-native-nitro-ui's test snapshot; nothing reads one here.
  func publishState() {}

  // MARK: - Lifecycle

  func afterUpdate() throws {
    applyWrite()
    syncText()
    guard isDirty else { return }
    isDirty = false
    view.commit()
  }

  // MARK: - Methods

  func focus() throws {
    DispatchQueue.main.async { [weak self] in
      guard let self, self.model.editable else { return }
      guard let control = self.model.control, control.window != nil else {
        // Not built or not on screen yet: the control takes focus when it gets a window.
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
}

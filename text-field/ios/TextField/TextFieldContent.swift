// The TextField's model and SwiftUI content, shared by the React Native and NitroUI hosts.

import Combine
import SwiftUI
import UIKit

final class TextFieldModel: NitroUiModel {
  /// The text, behind the event-count handshake. `unreported` is never set: it is for values
  /// sampled faster than frames (a drag), and per keystroke it would make a fast typist's writes
  /// permanently stale.
  var state = NitroUiControlledValue<NitroUiText>(displayed: NitroUiText(""))
  var defaultValue: String?
  var didApplyDefault = false
  var placeholder: String?
  var multiline = false
  var keyboardType = "default"
  var autoCapitalize = "sentences"
  var autoCorrect = true
  var secureTextEntry = false
  var maxLength: Int?
  var returnKeyType = "default"
  var editable = true
  var accessibilityLabel: String?
  /// Look and autofill. `nil` keeps the platform's (body font, label colours, natural alignment,
  /// no content type), which is what the React Native host never sets.
  var textColor: UIColor?
  var placeholderColor: UIColor?
  var fontSize: CGFloat?
  var fontWeight: String?
  var textAlign: String?
  var contentType: String?
  /// `submit`, `blurAndSubmit` or `newline`; `nil` is the original behaviour: a single line
  /// submits and blurs, multiline inserts a newline.
  var submitBehavior: String?
  var sizingKey = ""
  /// What the last `value` write that differed from the text came to.
  var lastWrite = "none"
  /// Whether the field is first responder, as its own begin/end callbacks said.
  var focused = false
  /// A `focus()` that arrived before the control had a window to focus in.
  var focusWhenReady = false
  /// Whether the control held marked text the last time it reported an edit, so the
  /// edit that ends a composition is known as one (see `userEdited`).
  var wasComposing = false
  /// What a `maxLength` cut owes the caret while UIKit ends the composition's commit that cut was
  /// made in. `nil` when no cut is waiting on one.
  var owedCaret: NitroUiOwedCaret?
  /// Where the open composition began, as the control reports it: text that repeats the composed
  /// characters hides the location when a cut compares the text before and after. `nil` with no
  /// composition open.
  var markedStart: Int?
  /// A `maxLength` cut is being written into the control: the selection changes those writes make
  /// say nothing about where the caret the field ends up with belongs.
  var applyingCut = false

  var onChange: ((_ value: String, _ eventCount: Double) -> Void)?
  var onFocusChange: ((_ focused: Bool) -> Void)?
  var onSubmit: ((_ text: String) -> Void)?

  /// The live UIKit control. Weak: the SwiftUI representable owns it.
  weak var control: NitroUiTextControl?
  /// Where the control reports to. Weak: the Hybrid View owns the host, which owns this model. A
  /// protocol, so that SearchField can drive the same model.
  weak var owner: (any NitroUiTextOwner)?

  override init() {
    super.init()
  }

  /// `secureTextEntry` as the control applies it: single-line only, as in RN.
  var secureApplied: Bool { secureTextEntry && !multiline }
  /// Whether return submits (rather than inserting a newline): always on a single line, and on
  /// multiline only when `submitBehavior` asks for it.
  var submitsOnReturn: Bool { !multiline || (submitBehavior != nil && submitBehavior != "newline") }
}

// MARK: - The two UIKit controls

/// The single-line control: a `UITextField`, undecorated like RN's `TextInput`.
final class NitroUiSingleLineField: UITextField, UITextFieldDelegate, NitroUiTextControl {
  /// Strong: `TextFieldModel.control` is weak, so there is no cycle.
  private let model: TextFieldModel
  /// Keeps our own writes from re-entering `editingChanged` as user edits.
  private var applying = false

  init(model: TextFieldModel) {
    self.model = model
    super.init(frame: .zero)
    delegate = self
    borderStyle = .none
    font = NitroUiTextTraits.font
    adjustsFontForContentSizeCategory = true
    textColor = .label
    addTarget(self, action: #selector(editingChanged), for: .editingChanged)
    addTarget(self, action: #selector(didBegin), for: .editingDidBegin)
    addTarget(self, action: #selector(didEnd), for: .editingDidEnd)
    text = model.state.displayed.string
    nuiApply()
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) {
    fatalError("nitro-ui: NitroUiSingleLineField cannot be built from a nib")
  }

  var nuiText: String { text ?? "" }
  var nuiComposing: Bool { NitroUiTextTraits.composing(self) }
  var nuiModel: TextFieldModel { model }

  func nuiSetText(_ next: String) {
    applying = true
    text = next
    applying = false
  }

  func nuiSetCaret(at utf16Offset: Int) {
    guard let caret = position(from: beginningOfDocument, offset: utf16Offset) else {
      return
    }
    selectedTextRange = textRange(from: caret, to: caret)
  }

  func nuiReportEdit() {
    guard !applying else { return }
    model.owner?.userEdited(self)
  }

  /// UIKit's own end of a composition: it commits the marked text, reporting the edit from inside
  /// that call, and its insertion point settles after that report - sometimes before this returns,
  /// more often a pass later, where the selection callback takes it from here.
  override func unmarkText() {
    super.unmarkText()
    nuiSettleCaret()
  }

  func nuiApply() {
    // A `UITextInputTraits` setter does not reach a keyboard that is already up: the keyboard reads
    // the traits when it attaches. So only what changed is written, and a change on a focused field
    // reloads its input views.
    let traits = NitroUiTextTraits.Resolved(model)
    var traitsChanged = false
    if keyboardType != traits.keyboard { keyboardType = traits.keyboard; traitsChanged = true }
    if autocapitalizationType != traits.capitalization {
      autocapitalizationType = traits.capitalization
      traitsChanged = true
    }
    if autocorrectionType != traits.correction { autocorrectionType = traits.correction; traitsChanged = true }
    if spellCheckingType != traits.spelling { spellCheckingType = traits.spelling; traitsChanged = true }
    let returnKey = NitroUiTextTraits.returnKey(model.returnKeyType)
    if returnKeyType != returnKey { returnKeyType = returnKey; traitsChanged = true }
    if isSecureTextEntry != model.secureApplied {
      isSecureTextEntry = model.secureApplied
      traitsChanged = true
      // Toggling secure entry on a field that has text leaves it drawn with the previous mode's
      // glyph metrics and caret; writing the text again redraws it.
      let original = attributedText
      applying = true
      attributedText = NSAttributedString()
      attributedText = original
      applying = false
    }
    let contentType = NitroUiTextTraits.contentType(model.contentType)
    if textContentType != contentType { textContentType = contentType; traitsChanged = true }
    if traitsChanged, isFirstResponder { reloadInputViews() }
    let look = NitroUiTextTraits.Look(model, in: self)
    if font != look.font { font = look.font; invalidateIntrinsicContentSize() }
    if textColor != look.textColor { textColor = look.textColor }
    if textAlignment != look.alignment { textAlignment = look.alignment }
    let placeholderText = model.placeholder.map {
      NSAttributedString(string: $0, attributes: [.font: look.font, .foregroundColor: look.placeholderColor])
    }
    if attributedPlaceholder != placeholderText { attributedPlaceholder = placeholderText }
    if isEnabled != model.editable { isEnabled = model.editable }
    if accessibilityLabel != model.accessibilityLabel { accessibilityLabel = model.accessibilityLabel }
    if !model.editable, isFirstResponder { _ = resignFirstResponder() }
    model.owner?.publishState()
  }

  override func didMoveToWindow() {
    super.didMoveToWindow()
    if window != nil, model.focusWhenReady {
      model.focusWhenReady = false
      _ = becomeFirstResponder()
    }
  }

  /// `editable == false` takes no focus from any route: a tap, `focus()`, VoiceOver. `isEnabled`
  /// alone is not enough: a touch delivered straight to a disabled field still makes it first
  /// responder.
  override var canBecomeFirstResponder: Bool {
    model.editable && super.canBecomeFirstResponder
  }

  // MARK: Editing

  func textFieldShouldBeginEditing(_ textField: UITextField) -> Bool {
    model.editable
  }

  func textField(
    _ textField: UITextField,
    shouldChangeCharactersIn range: NSRange,
    replacementString string: String
  ) -> Bool {
    nuiShouldChangeCharacters(in: range, replacement: string)
  }

  /// UIKit's own clear button: refuse it on a field that is not editable, and let the
  /// `editingChanged` it causes report the empty text as the edit it is.
  func textFieldShouldClear(_ textField: UITextField) -> Bool {
    nuiAllowsClear
  }

  @objc private func editingChanged() {
    nuiReportEdit()
  }

  @objc private func didBegin() {
    model.owner?.focusMoved(true)
  }

  @objc private func didEnd() {
    model.owner?.focusMoved(false)
  }

  func textFieldShouldReturn(_ textField: UITextField) -> Bool {
    nuiSubmitFromReturn()
    return false
  }

  func textFieldDidChangeSelection(_ textField: UITextField) {
    nuiSelectionChanged()
  }
}

/// The multi-line control: a `UITextView`, made to look like the single-line one
/// (no insets, no padding) and given the placeholder `UITextView` does not have.
final class NitroUiMultiLineField: UITextView, UITextViewDelegate, NitroUiTextControl {
  private let model: TextFieldModel
  private var applying = false
  private let placeholderLabel = UILabel()

  init(model: TextFieldModel) {
    self.model = model
    super.init(frame: .zero, textContainer: nil)
    delegate = self
    backgroundColor = .clear
    font = NitroUiTextTraits.font
    adjustsFontForContentSizeCategory = true
    textColor = .label
    textContainerInset = .zero
    textContainer.lineFragmentPadding = 0
    placeholderLabel.font = NitroUiTextTraits.font
    placeholderLabel.adjustsFontForContentSizeCategory = true
    placeholderLabel.textColor = .placeholderText
    placeholderLabel.numberOfLines = 0
    placeholderLabel.isAccessibilityElement = false
    addSubview(placeholderLabel)
    text = model.state.displayed.string
    nuiApply()
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) {
    fatalError("nitro-ui: NitroUiMultiLineField cannot be built from a nib")
  }

  var nuiText: String { text ?? "" }
  var nuiComposing: Bool { NitroUiTextTraits.composing(self) }
  var nuiModel: TextFieldModel { model }

  func nuiSetText(_ next: String) {
    applying = true
    text = next
    applying = false
    updatePlaceholder()
  }

  func nuiSetCaret(at utf16Offset: Int) {
    selectedRange = NSRange(location: utf16Offset, length: 0)
  }

  /// The text changed by hand: the placeholder goes away with it, the height follows
  /// the line count, and only then is the edit reported.
  func nuiReportEdit() {
    guard !applying else { return }
    updatePlaceholder()
    invalidateIntrinsicContentSize()
    model.owner?.userEdited(self)
  }

  /// UIKit's own end of a composition, and the insertion point it settles after reporting the edit
  /// (see `NitroUiSingleLineField`).
  override func unmarkText() {
    super.unmarkText()
    nuiSettleCaret()
  }

  func nuiApply() {
    // A trait change on a focused field reloads its input views (see `NitroUiSingleLineField`).
    let traits = NitroUiTextTraits.Resolved(model)
    var traitsChanged = false
    if keyboardType != traits.keyboard { keyboardType = traits.keyboard; traitsChanged = true }
    if autocapitalizationType != traits.capitalization {
      autocapitalizationType = traits.capitalization
      traitsChanged = true
    }
    if autocorrectionType != traits.correction { autocorrectionType = traits.correction; traitsChanged = true }
    if spellCheckingType != traits.spelling { spellCheckingType = traits.spelling; traitsChanged = true }
    // Return is a submit key only when it doesn't insert a newline.
    let returnKey = model.submitsOnReturn ? NitroUiTextTraits.returnKey(model.returnKeyType) : .default
    if returnKeyType != returnKey { returnKeyType = returnKey; traitsChanged = true }
    let contentType = NitroUiTextTraits.contentType(model.contentType)
    if textContentType != contentType { textContentType = contentType; traitsChanged = true }
    if traitsChanged, isFirstResponder { reloadInputViews() }
    let look = NitroUiTextTraits.Look(model, in: self)
    if font != look.font {
      font = look.font
      placeholderLabel.font = look.font
      invalidateIntrinsicContentSize()
      setNeedsLayout()
    }
    if textColor != look.textColor { textColor = look.textColor }
    if placeholderLabel.textColor != look.placeholderColor { placeholderLabel.textColor = look.placeholderColor }
    if textAlignment != look.alignment {
      textAlignment = look.alignment
      placeholderLabel.textAlignment = look.alignment
    }
    if placeholderLabel.text != model.placeholder {
      placeholderLabel.text = model.placeholder
      setNeedsLayout()
    }
    if isEditable != model.editable { isEditable = model.editable }
    if accessibilityLabel != model.accessibilityLabel { accessibilityLabel = model.accessibilityLabel }
    if !model.editable, isFirstResponder { _ = resignFirstResponder() }
    updatePlaceholder()
    model.owner?.publishState()
  }

  private func updatePlaceholder() {
    placeholderLabel.isHidden = !(text ?? "").isEmpty
  }

  override func layoutSubviews() {
    super.layoutSubviews()
    let width = max(0, bounds.width)
    let size = placeholderLabel.sizeThatFits(CGSize(width: width, height: .greatestFiniteMagnitude))
    placeholderLabel.frame = CGRect(x: 0, y: 0, width: width, height: size.height)
  }

  override func didMoveToWindow() {
    super.didMoveToWindow()
    if window != nil, model.focusWhenReady {
      model.focusWhenReady = false
      _ = becomeFirstResponder()
    }
  }

  /// `editable == false` takes no focus from any route.
  override var canBecomeFirstResponder: Bool {
    model.editable && super.canBecomeFirstResponder
  }

  /// What iOS 15 lays the representable out with (it has no `sizeThatFits`): the
  /// height of the text at the current width.
  override var intrinsicContentSize: CGSize {
    let width = bounds.width > 0 ? bounds.width : UIView.layoutFittingExpandedSize.width
    let size = sizeThatFits(CGSize(width: width, height: .greatestFiniteMagnitude))
    return CGSize(width: UIView.noIntrinsicMetric, height: size.height)
  }

  // MARK: Editing

  func textViewShouldBeginEditing(_ textView: UITextView) -> Bool {
    model.editable
  }

  func textView(_ textView: UITextView, shouldChangeTextIn range: NSRange, replacementText string: String) -> Bool {
    // With `submitBehavior` `submit` or `blurAndSubmit`, return submits instead of inserting a line.
    if string == "\n", model.submitsOnReturn, markedTextRange == nil {
      nuiSubmitFromReturn()
      return false
    }
    return nuiShouldChangeCharacters(in: range, replacement: string)
  }

  func textViewDidChange(_ textView: UITextView) {
    nuiReportEdit()
  }

  func textViewDidBeginEditing(_ textView: UITextView) {
    model.owner?.focusMoved(true)
  }

  func textViewDidEndEditing(_ textView: UITextView) {
    model.owner?.focusMoved(false)
  }

  func textViewDidChangeSelection(_ textView: UITextView) {
    nuiSelectionChanged()
  }
}

// MARK: - SwiftUI

/// One representable per shape. The control is built once in `makeUIView`; every later SwiftUI
/// update only re-applies configuration (`nuiApply`), never the text, so it cannot overwrite what
/// is being typed.
private struct SingleLineBox: UIViewRepresentable {
  @ObservedObject var model: TextFieldModel

  func makeUIView(context: Context) -> NitroUiSingleLineField {
    let field = NitroUiSingleLineField(model: model)
    field.setContentHuggingPriority(.defaultLow, for: .horizontal)
    field.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
    model.control = field
    model.owner?.publishState()
    return field
  }

  func updateUIView(_ uiView: NitroUiSingleLineField, context: Context) {
    uiView.nuiApply()
  }

  /// The box's width, and the field's own line height: a single-line field's height does not depend
  /// on its text or its width.
  @available(iOS 16.0, *)
  func sizeThatFits(_ proposal: ProposedViewSize, uiView: NitroUiSingleLineField, context: Context) -> CGSize? {
    let height = ceil(uiView.intrinsicContentSize.height)
    return CGSize(width: proposal.width ?? uiView.intrinsicContentSize.width, height: height)
  }

  static func dismantleUIView(_ uiView: NitroUiSingleLineField, coordinator: ()) {
    if uiView.isFirstResponder { _ = uiView.resignFirstResponder() }
  }
}

private struct MultiLineBox: UIViewRepresentable {
  @ObservedObject var model: TextFieldModel

  func makeUIView(context: Context) -> NitroUiMultiLineField {
    let field = NitroUiMultiLineField(model: model)
    field.setContentHuggingPriority(.defaultLow, for: .horizontal)
    field.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
    model.control = field
    model.owner?.publishState()
    return field
  }

  func updateUIView(_ uiView: NitroUiMultiLineField, context: Context) {
    uiView.nuiApply()
  }

  /// The height of the text at the box's width: the auto-grow.
  @available(iOS 16.0, *)
  func sizeThatFits(_ proposal: ProposedViewSize, uiView: NitroUiMultiLineField, context: Context) -> CGSize? {
    let width = proposal.width ?? max(uiView.bounds.width, 1)
    let fitted = uiView.sizeThatFits(CGSize(width: width, height: .greatestFiniteMagnitude))
    return CGSize(width: width, height: ceil(fitted.height))
  }

  static func dismantleUIView(_ uiView: NitroUiMultiLineField, coordinator: ()) {
    if uiView.isFirstResponder { _ = uiView.resignFirstResponder() }
  }
}

/// The SwiftUI half: one branch per shape. A `multiline` change swaps the control
/// (and so its focus), as it does in RN, where a multi-line field is another view.
struct TextFieldContent: NitroUIContent {
  @ObservedObject private var model: TextFieldModel

  init(model: TextFieldModel) {
    self.model = model
  }

  var body: some View {
    if model.multiline {
      MultiLineBox(model: model)
    } else {
      SingleLineBox(model: model)
    }
  }
}

// MARK: - Hybrid View

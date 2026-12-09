// The Progress in NitroUI: react-native-nitro-ui's SwiftUI `ProgressView` (`ProgressContent`,
// shared) in a NitroUI view.

import NitroLayout
import NitroModules
import NitroUIRenderer
import SwiftUI
import UIKit

final class HybridProgressIndicatorView: HybridProgressIndicatorViewSpec {
  typealias AllowedChildrenType = Never

  let view = NitroControlHost<ProgressContent>(model: ProgressModel())
  let layoutNode = LayoutNode()
  var parentReference: (any HybridViewSpec)?
  var gestureRecognizers: [any HybridGestureRecognizerSpec] = []
  private var measureContext: NitroControlMeasure?
  private let windowObserver = NitroUiProgressWindowObserver()
  private var isDirty = true

  override init() throws {
    try super.init()
    // The default variant is linear: a bar takes the width it is given.
    view.sizing = .fillWidth
    let host = view
    measureContext = NitroControlMeasure(node: layoutNode) { width, widthMode, height, heightMode in
      host.measure(width: width, widthMode: widthMode, height: height, heightMode: heightMode)
    }
    let node = layoutNode.ref
    view.markLayoutDirty = { NLMarkDirty(node) }
    // The indicator animates only while it is in a window.
    windowObserver.frame = .zero
    windowObserver.isUserInteractionEnabled = false
    windowObserver.isAccessibilityElement = false
    windowObserver.onChange = { [weak self] inWindow in
      self?.model.inWindow = inWindow
    }
    view.addSubview(windowObserver)
  }

  private var model: ProgressModel { view.model }

  var variant: String {
    get { model.variant }
    set {
      let next = newValue == "circular" || newValue == "loading" ? newValue : "linear"
      guard next != model.variant else { return }
      model.variant = next
      // A circle sizes itself; a bar takes the width.
      view.sizing = model.isIntrinsicShape ? .intrinsic : .fillWidth
      view.noteSizeMayHaveChanged()
      isDirty = true
    }
  }

  var appearance: String {
    get { model.appearance }
    set { model.appearance = newValue == "wavy" ? "wavy" : "flat" }
  }

  var contained: Bool {
    get { model.contained }
    set { model.contained = newValue }
  }

  var value: Double? {
    get { model.value }
    set {
      guard newValue != model.value else { return }
      model.value = newValue
      isDirty = true
    }
  }

  private var tintRGBA: Double?
  var tintColor: Double? {
    get { tintRGBA }
    set {
      guard newValue != tintRGBA else { return }
      tintRGBA = newValue
      model.tint = newValue.map { UIColor(rgba: UInt32($0)) }
      isDirty = true
    }
  }

  private var trackRGBA: Double?
  var trackColor: Double? {
    get { trackRGBA }
    set {
      trackRGBA = newValue
      model.track = newValue.map { UIColor(rgba: UInt32($0)) }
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

  var onNativeSizeChange: (any Callback<(), Void>)? {
    didSet {
      let callback = onNativeSizeChange
      view.onSizeChange = callback.map { callback in { callback.callAndForget(()) } }
    }
  }

  func afterUpdate() throws {
    guard isDirty else { return }
    isDirty = false
    view.commit()
  }
}

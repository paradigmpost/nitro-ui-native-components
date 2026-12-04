// LayoutView on iOS: a plain UIView whose `setFrame` also reports the frame to JS.
//
// NitroUI's own View (`HybridContainerView`) is final and its view class internal, so this one is a
// plain UIView: box shadows and gradient backgrounds aren't drawn.

internal import NitroModules
internal import NitroUIRenderer
internal import UIKit

final class HybridNativeLayoutView: HybridNativeLayoutViewSpec {
  typealias AllowedChildrenType = any View

  let view = UIView()
  let layoutNode = LayoutNode()
  var parentReference: (any HybridViewSpec)?
  var gestureRecognizers: [any HybridGestureRecognizerSpec] = []

  var onFrameChange: (any Callback<(Double, Double, Double, Double), Void>)?

  override init() throws {
    try super.init()
  }

  // NitroUI's layout engine calls this only when the frame or insets changed. The body is NitroUI's
  // default `View.setFrame`, which a type can't call once it implements its own.
  func setFrame(frame: Frame) throws {
    view.bounds.size = CGSize(width: frame.width, height: frame.height)
    view.center = CGPoint(x: frame.x + frame.width / 2, y: frame.y + frame.height / 2)
    // Runs on the JS dispatcher after the current layout pass, not inside it
    onFrameChange?.callAndForget((frame.x, frame.y, frame.width, frame.height))
  }
}

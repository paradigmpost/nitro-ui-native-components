internal import NitroModules
internal import NitroUIRenderer
internal import UIKit

// LayoutView's additions to NitroUI's HybridContainerView (copied beside this file). An extension, so
// the copy needs no more than the `onFrameChange` storage.
extension HybridContainerView {
  /// Applies the frame as NitroUI's View does, then reports it to JS.
  func setFrame(frame: Frame) throws {
    view.bounds.size = CGSize(width: frame.width, height: frame.height)
    view.center = CGPoint(x: frame.x + frame.width / 2,
                          y: frame.y + frame.height / 2)
    onFrameChange?.callAndForget((frame.x, frame.y, frame.width, frame.height))
  }

  // NitroUI's View extension styles a box shadow's content view, and adds children to it, only for
  // its own (internal) ShadowContentHost. These do the same for the copy's NativeContainerView, as
  // NitroUI's View.swift does.

  var borderWidth: Double? {
    get { view.styledContent.layer.borderWidth }
    set {
      view.styledContent.layer.borderWidth = newValue ?? 0
      view.setNeedsLayout()
    }
  }

  var borderColor: Double? {
    guard let color = view.styledContent.layer.borderColor else { return nil }
    return UIColor(cgColor: color).rgba.map(Double.init)
  }

  func setBorderColor(color: Double?) throws {
    guard let color else {
      view.styledContent.layer.borderColor = nil
      return
    }
    guard let rgba = UInt32(exactly: color) else {
      throw RuntimeError("Invalid border color \(color): expected an integer between 0 and 0xffffffff in 0xRRGGBBAA format.")
    }
    view.styledContent.layer.borderColor = UIColor(rgba: rgba).cgColor
  }

  var maskedCorners: [Corner] {
    get {
      let mask = view.styledContent.layer.maskedCorners
      return [Corner.topleft, .topright, .bottomleft, .bottomright].filter { mask.contains($0.toCACornerMask()) }
    }
    set {
      view.styledContent.layer.maskedCorners = newValue.reduce(into: CACornerMask()) { $0.formUnion($1.toCACornerMask()) }
      view.updateBackgroundGradientCorners()
    }
  }

  var cornerCurve: CornerCurve {
    get { CornerCurve(view.styledContent.layer.cornerCurve) }
    set {
      view.styledContent.layer.cornerCurve = newValue.toUICornerCurve()
      view.updateBackgroundGradientCorners()
    }
  }

  var clipsToBounds: Bool {
    get { view.styledContent.clipsToBounds }
    set { view.styledContent.clipsToBounds = newValue }
  }

  func appendChild(child: any HybridViewSpec) throws {
    view.styledContent.addSubview(child.view)
    child.parentReference = self
  }

  func insertBefore(child: any HybridViewSpec, beforeChild: any HybridViewSpec) throws {
    if child === beforeChild { return }
    view.styledContent.insertSubview(child.view, belowSubview: beforeChild.view)
    child.parentReference = self
  }
}

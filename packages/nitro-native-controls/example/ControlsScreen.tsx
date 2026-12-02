// A screen for NitroUI's example app that exercises nitro-native-controls. scripts/sync-to-nitro-ui.sh
// copies it in; it is not part of the package.
import { useState, type ReactNode } from 'react'
import { ScrollView, ScrollViewContent, View, useSafeAreaInsets } from 'nitro-ui-renderer'
import { Checkbox, Progress, SegmentedControl, Slider, Switch } from 'nitro-native-controls'
import { Text } from './Text'

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 16 }}>
      <Text fontSize={15} layout={{ flex: 1 }}>{label}</Text>
      {children}
    </View>
  )
}

export function ControlsScreen() {
  const insets = useSafeAreaInsets()
  const [on, setOn] = useState(false)
  const [changes, setChanges] = useState(0)
  const [level, setLevel] = useState(0.25)
  const [segment, setSegment] = useState(0)
  const longOptions = segment === 2
  const [accepted, setAccepted] = useState(false)
  const [grown, setGrown] = useState(false)

  return (
    <ScrollView layout={{ flex: 1 }} contentInsetAdjustmentBehavior="never">
      <ScrollViewContent layout={{ padding: 20, paddingTop: insets.top + 20, paddingBottom: insets.bottom + 20 }}>
        <Text fontSize={13} color="gray">nitro-native-controls · Switch</Text>
        <Row label={`controlled: ${on ? 'on' : 'off'} (${changes} changes)`}>
          <Switch
            value={on}
            onValueChange={(next) => {
              setOn(next)
              setChanges((count) => count + 1)
            }}
            accessibilityLabel="controlled switch"
          />
        </Row>
        <Row label="uncontrolled, defaultValue false">
          <Switch accessibilityLabel="uncontrolled off" />
        </Row>
        <Row label="uncontrolled, defaultValue true">
          <Switch defaultValue accessibilityLabel="uncontrolled on" />
        </Row>
        <Row label="rejects every change">
          <Switch value={false} onValueChange={() => {}} accessibilityLabel="rejecting switch" />
        </Row>
        <Row label="disabled">
          <Switch defaultValue disabled accessibilityLabel="disabled switch" />
        </Row>
        <Row label="tintColor #7c3aed">
          <Switch defaultValue tintColor="#7c3aed" accessibilityLabel="tinted switch" />
        </Row>
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 24 }}>
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <Switch defaultValue accessibilityLabel="sized switch" />
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <Text fontSize={13} color="gray" layout={{ marginLeft: 8, flex: 1 }}>red bars touch the switch's measured box</Text>
        </View>

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>Progress</Text>
        <Progress value={level} accessibilityLabel="linear progress" layout={{ marginTop: 12 }} />
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 12 }}>
          <Progress variant="circular" accessibilityLabel="circular progress" />
          <Progress variant="circular" value={level} tintColor="#7c3aed" accessibilityLabel="circular determinate" layout={{ marginLeft: 16 }} />
          <Text fontSize={13} color="gray" layout={{ marginLeft: 12, flex: 1 }}>indeterminate, then determinate</Text>
        </View>

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>Slider (drives the progress)</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`level: ${level.toFixed(2)}`}</Text>
        <Slider value={level} onValueChange={setLevel} step={0.25} accessibilityLabel="level slider" layout={{ marginTop: 8 }} />
        <Slider defaultValue={0.5} disabled accessibilityLabel="disabled slider" layout={{ marginTop: 8 }} />

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>SegmentedControl</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`segment: ${segment}`}</Text>
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 8 }}>
          <SegmentedControl
            options={['One', 'Two', 'Long labels']}
            selectedIndex={segment}
            onChange={({ index }) => setSegment(index)}
            accessibilityLabel="segments"
          />
        </View>
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 12 }}>
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <SegmentedControl
            options={longOptions ? ['A much longer first label', 'B'] : ['A', 'B']}
            accessibilityLabel="resizing segments"
          />
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
        </View>

        <Text fontSize={13} color="gray" layout={{ marginTop: 32 }}>Checkbox</Text>
        <Text fontSize={15} layout={{ marginTop: 8 }}>{`accepted: ${accepted}`}</Text>
        <Checkbox checked={accepted} onCheckedChange={setAccepted} label="Accept the terms" accessibilityLabel="accept checkbox" layout={{ marginTop: 8 }} />
        <Checkbox defaultChecked iosStyle="square" label="Square, uncontrolled" accessibilityLabel="square checkbox" layout={{ marginTop: 8 }} />
        <Checkbox checked indeterminate label="Indeterminate (Android)" accessibilityLabel="indeterminate checkbox" tintColor="#7c3aed" layout={{ marginTop: 8 }} />
        <Checkbox defaultChecked disabled label="Disabled" accessibilityLabel="disabled checkbox" layout={{ marginTop: 8 }} />
        <View layout={{ flexDirection: 'row', alignItems: 'center', marginTop: 12 }}>
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
          <Checkbox
            checked={grown}
            onCheckedChange={setGrown}
            label={grown ? 'Checked, with a much longer label' : 'Grow'}
            accessibilityLabel="growing checkbox"
          />
          <View style={{ background: '#e5484d' }} layout={{ width: 8, height: 40 }} />
        </View>
        <View layout={{ height: 120 }} />
      </ScrollViewContent>
    </ScrollView>
  )
}

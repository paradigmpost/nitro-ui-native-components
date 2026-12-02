// A screen for NitroUI's example app that exercises nitro-native-controls. scripts/sync-to-nitro-ui.sh
// copies it in; it is not part of the package.
import { useState, type ReactNode } from 'react'
import { ScrollView, ScrollViewContent, View, useSafeAreaInsets } from 'nitro-ui-renderer'
import { Switch } from 'nitro-native-controls'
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
      </ScrollViewContent>
    </ScrollView>
  )
}

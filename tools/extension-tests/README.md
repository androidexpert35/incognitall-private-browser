# Extension tests

Tests for the rule matching of the built-in extension (`app/src/main/assets/farbling_extension/`), which has no Android or browser dependency. They need Node 20 or later and no packages:

```
node --test "tools/extension-tests/*.test.js"
```

How the extension works inside Gecko is covered by `ContentBlockingDeviceTest` in `app/src/androidTest/`.

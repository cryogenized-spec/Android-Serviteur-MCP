/** Native tool contracts; keep aligned with Android NativeTools.names. */
export const nativeTools = [
  {
    "name": "thermal_status",
    "description": "Read Android thermal severity and battery saver state.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "screen_status",
    "description": "Read interactive and device lock state without capturing the display.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "audio_status",
    "description": "Read media, ring, alarm and notification volume and mute state.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "connectivity_details",
    "description": "Read estimated active network bandwidth, metered and validation status; not a speed test.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "camera_inventory",
    "description": "List available camera lenses, flash availability and sensor orientation; no image capture.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "location_status",
    "description": "Read granted location permissions and enabled providers; does not return coordinates.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "location_get",
    "description": "Read the last cached device location with accuracy and age, only while Serviteur is visible and Android location permission is granted. Does not activate continuous tracking.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "apps_list",
    "description": "List launcher-visible applications in the current Android profile while Serviteur is visible.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "app_open",
    "description": "Request opening a launcher-visible application by package name while Serviteur is visible and unlocked.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "package": {
          "type": "string",
          "minLength": 1,
          "maxLength": 255,
          "pattern": "^[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)*$"
        }
      },
      "required": [
        "package"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "settings_open",
    "description": "Open a native Android settings panel while Serviteur is visible.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "panel": {
          "type": "string",
          "enum": [
            "wifi",
            "bluetooth",
            "network",
            "display",
            "sound",
            "location",
            "battery",
            "serviteur"
          ]
        }
      },
      "required": [
        "panel"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "haptic_feedback",
    "description": "Trigger a short vibration while Serviteur is visible; returns whether request was accepted.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "durationMs": {
          "type": "integer",
          "minimum": 1,
          "maximum": 1000
        }
      },
      "required": [
        "durationMs"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "notifications_status",
    "description": "Read Serviteur notification permission and active notification count; does not read other apps.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "notification_post",
    "description": "Show a local Serviteur message notification using the Android notification permission.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "title": {
          "type": "string",
          "minLength": 1,
          "maxLength": 100
        },
        "message": {
          "type": "string",
          "minLength": 1,
          "maxLength": 500
        }
      },
      "required": [
        "title",
        "message"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "files_selected_metadata",
    "description": "Read metadata for the document the user selected using Android's system picker for this session.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "files_selected_read_text",
    "description": "Read an explicitly selected UTF-8 text or JSON document, up to 64 KiB. No filesystem traversal.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "vault_status",
    "description": "Check whether the user has shared a vault folder during this session.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "vault_list",
    "description": "List Markdown files and folders under a selected vault-relative directory; empty path is root.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "path": {
          "type": "string",
          "maxLength": 1024
        }
      },
      "required": [
        "path"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "vault_read",
    "description": "Read UTF-8 Markdown and SHA-256 revision from a selected vault.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "path": {
          "type": "string",
          "minLength": 1,
          "maxLength": 1024
        }
      },
      "required": [
        "path"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "vault_create",
    "description": "Create a new Markdown file in an existing vault folder without overwriting a file.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "path": {
          "type": "string",
          "minLength": 1,
          "maxLength": 1024
        },
        "text": {
          "type": "string",
          "maxLength": 65536
        }
      },
      "required": [
        "path",
        "text"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "vault_update",
    "description": "Update Markdown only if its current SHA-256 matches the supplied revision. Provider writes are not guaranteed atomic.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "path": {
          "type": "string",
          "minLength": 1,
          "maxLength": 1024
        },
        "text": {
          "type": "string",
          "maxLength": 65536
        },
        "expectedSha256": {
          "type": "string",
          "pattern": "^[a-f0-9]{64}$"
        }
      },
      "required": [
        "path",
        "text",
        "expectedSha256"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": true,
      "openWorldHint": true
    }
  },
  {
    "name": "vault_mkdir",
    "description": "Create a directory under an existing vault folder.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "path": {
          "type": "string",
          "minLength": 1,
          "maxLength": 1024
        }
      },
      "required": [
        "path"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "files_selected_read_chunk",
    "description": "Read a byte range from the document explicitly selected by the user, if its provider supports seeking. Returns base64, SHA-256, offsets and end-of-file status.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "offset": {
          "type": "integer",
          "minimum": 0,
          "maximum": 1073741824
        },
        "length": {
          "type": "integer",
          "minimum": 1,
          "maximum": 65536
        }
      },
      "required": [
        "offset",
        "length"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "file_receive_begin",
    "description": "Stage one incoming file in private application cache. Saving requires the user's Android document picker.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "name": {
          "type": "string",
          "minLength": 1,
          "maxLength": 255
        },
        "mimeType": {
          "type": "string",
          "minLength": 3,
          "maxLength": 127
        },
        "totalBytes": {
          "type": "integer",
          "minimum": 0,
          "maximum": 134217728
        },
        "sha256": {
          "type": "string",
          "pattern": "^[a-f0-9]{64}$"
        }
      },
      "required": [
        "name",
        "mimeType",
        "totalBytes",
        "sha256"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "file_receive_chunk",
    "description": "Append a canonical Base64 chunk at the current received byte offset.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "transferId": {
          "type": "string",
          "pattern": "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$"
        },
        "offset": {
          "type": "integer",
          "minimum": 0,
          "maximum": 134217728
        },
        "base64": {
          "type": "string",
          "minLength": 4,
          "maxLength": 87384
        }
      },
      "required": [
        "transferId",
        "offset",
        "base64"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "file_receive_finish",
    "description": "Verify the complete staged file against its declared SHA-256. Does not write to shared storage.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "transferId": {
          "type": "string",
          "pattern": "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$"
        }
      },
      "required": [
        "transferId"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "file_receive_status",
    "description": "Read current incoming transfer progress and verification state.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "file_receive_cancel",
    "description": "Discard the staged incoming file.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "transferId": {
          "type": "string",
          "pattern": "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$"
        }
      },
      "required": [
        "transferId"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": true,
      "openWorldHint": false
    }
  },
  {
    "name": "browser_screenshot",
    "description": "Capture the visible Serviteur GeckoView browser viewport as a JPEG image. Requires an active session and focused browser.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_scroll",
    "description": "Scroll the visible Serviteur browser by fractions of its viewport dimensions; positive y scrolls down.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "x": {
          "type": "number",
          "minimum": -3,
          "maximum": 3
        },
        "y": {
          "type": "number",
          "minimum": -3,
          "maximum": 3
        }
      },
      "required": [
        "x",
        "y"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "sensor_read",
    "description": "Read one standard physical sensor by key.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "sensor": {
          "type": "string",
          "enum": [
            "accelerometer",
            "linearAcceleration",
            "gravity",
            "gyroscope",
            "magneticField",
            "rotationVector",
            "gameRotationVector",
            "light",
            "proximity",
            "pressure",
            "ambientTemperature",
            "relativeHumidity"
          ]
        }
      },
      "required": [
        "sensor"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "sensor_sample",
    "description": "Collect a bounded on-demand window from a standard sensor, returning actual timing and accuracy.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "sensor": {
          "type": "string",
          "enum": [
            "accelerometer",
            "linearAcceleration",
            "gravity",
            "gyroscope",
            "magneticField",
            "rotationVector",
            "gameRotationVector",
            "light",
            "proximity",
            "pressure",
            "ambientTemperature",
            "relativeHumidity"
          ]
        },
        "durationMs": {
          "type": "integer",
          "minimum": 100,
          "maximum": 3000
        },
        "rateHz": {
          "type": "integer",
          "minimum": 1,
          "maximum": 50
        }
      },
      "required": [
        "sensor",
        "durationMs",
        "rateHz"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "level_measure",
    "description": "Measure screen-plane and edge tilt relative to horizontal using gravity; keep device still.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "compass_get",
    "description": "Read magnetic device heading and estimated heading accuracy if available; not true north or human heading.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "location_refresh",
    "description": "Request a cancellable, one-shot location fix while the authorized Android Serviteur activity is visible. Requires the device owner's Android location permission; GPS specifically requires precise permission. Returns acquisition status, not coordinates.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "provider": {
          "type": "string",
          "enum": [
            "automatic",
            "gps",
            "network"
          ]
        }
      },
      "required": [
        "provider"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "location_refresh_status",
    "description": "Read the current foreground location request status and fix age/accuracy. Use location_get to read an authorized fix.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "browser_inspect",
    "description": "Inspect visible headings and interactive controls on the locally shared GeckoView page. No hidden content or form values.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_click",
    "description": "Activate a visible element from the latest inspection of the locally shared page.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "generation": {
          "type": "string",
          "minLength": 36,
          "maxLength": 36
        },
        "elementId": {
          "type": "string",
          "pattern": "^[1-9][0-9]{0,2}$"
        }
      },
      "required": [
        "generation",
        "elementId"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": true,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_fill",
    "description": "Fill a visible ordinary text input from the latest inspection; excludes credential fields.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "generation": {
          "type": "string",
          "minLength": 36,
          "maxLength": 36
        },
        "elementId": {
          "type": "string",
          "pattern": "^[1-9][0-9]{0,2}$"
        },
        "text": {
          "type": "string",
          "maxLength": 4096
        }
      },
      "required": [
        "generation",
        "elementId",
        "text"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "app_share_text",
    "description": "Open Android's native share chooser with ordinary text. The user chooses the destination and completes sharing.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "text": {
          "type": "string",
          "minLength": 1,
          "maxLength": 16384
        }
      },
      "required": [
        "text"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "app_compose_email",
    "description": "Open a native email draft with recipient, subject and body. Does not send.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "recipient": {
          "type": "string",
          "maxLength": 254
        },
        "subject": {
          "type": "string",
          "maxLength": 200
        },
        "body": {
          "type": "string",
          "maxLength": 16384
        }
      },
      "required": [
        "recipient",
        "subject",
        "body"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "app_view_url",
    "description": "Open an HTTPS link in an Android app through the native chooser. Does not access the other app's data.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "url": {
          "type": "string",
          "maxLength": 8192
        }
      },
      "required": [
        "url"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "activity_start",
    "description": "Start locally authorized motion recognition while Serviteur is visible. Requires Android physical activity permission.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "activity_stop",
    "description": "Stop the current user-started motion history subscription.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "activity_status",
    "description": "Read local activity recognition state and last observation time.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "history_get",
    "description": "Read local motion-classification observations from the specified Unix millisecond timestamp.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "sinceUnixMs": {
          "type": "integer",
          "minimum": 0,
          "maximum": 9999999999999
        },
        "limit": {
          "type": "integer",
          "minimum": 1,
          "maximum": 200
        }
      },
      "required": [
        "sinceUnixMs",
        "limit"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "history_summary",
    "description": "Summarise locally recorded motion classifications, without interpreting sample counts as durations.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "sinceUnixMs": {
          "type": "integer",
          "minimum": 0,
          "maximum": 9999999999999
        }
      },
      "required": [
        "sinceUnixMs"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "history_clear",
    "description": "Delete locally recorded motion classifications on this device.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": true,
      "openWorldHint": false
    }
  },
  {
    "name": "screen_share_status",
    "description": "Report whether Android's explicitly user-consented MediaProjection screen-sharing session is active.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "screen_share_snapshot",
    "description": "Capture a JPEG of the current Android display only during an active locally approved MediaProjection session. Android secure surfaces remain protected.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "wake_status",
    "description": "Read Firebase wake configuration status without revealing tokens or credentials.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "wake_registration_token",
    "description": "Retrieve this device's Firebase push registration token for explicit registration with the user's trusted gateway. Wake must be enabled locally first.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_tabs_list",
    "description": "List open GeckoView tabs without query strings or fragments.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_tab_new",
    "description": "Open a new blank GeckoView session and select it.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_tab_select",
    "description": "Switch to an existing GeckoView tab by index.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "index": {
          "type": "integer",
          "minimum": 0,
          "maximum": 999
        }
      },
      "required": [
        "index"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_tab_close",
    "description": "Close a GeckoView tab by index; retain a blank tab if the final one is closed.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "index": {
          "type": "integer",
          "minimum": 0,
          "maximum": 999
        }
      },
      "required": [
        "index"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": true,
      "openWorldHint": true
    }
  },
  {
    "name": "app_share_selected_document",
    "description": "Open Android native chooser with the user-selected document; grants only temporary read access.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "app_view_selected_document",
    "description": "Open a locally selected document in a compatible Android application.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "app_dial",
    "description": "Open Android's dialer with the supplied number but do not place a call.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "number": {
          "type": "string",
          "minLength": 1,
          "maxLength": 32
        }
      },
      "required": [
        "number"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "app_sms_draft",
    "description": "Open an SMS draft with recipient and text; user must send it manually.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "number": {
          "type": "string",
          "minLength": 1,
          "maxLength": 32
        },
        "text": {
          "type": "string",
          "maxLength": 2000
        }
      },
      "required": [
        "number",
        "text"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "app_open_map",
    "description": "Open a map-app chooser focused on supplied coordinates; no location permission is required.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "latitude": {
          "type": "number",
          "minimum": -90,
          "maximum": 90
        },
        "longitude": {
          "type": "number",
          "minimum": -180,
          "maximum": 180
        }
      },
      "required": [
        "latitude",
        "longitude"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "screen_control_status",
    "description": "Report OS AccessibilityService availability and locally enabled assistive control state.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "screen_control_inspect",
    "description": "Inspect visible accessibility nodes in the current unlocked Android app, after local enabling and OS consent.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "screen_control_click",
    "description": "Activate a currently visible node previously inspected, identified by short-lived generation and elementId.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "generation": {
          "type": "string",
          "pattern": "^[a-f0-9-]{36}$"
        },
        "elementId": {
          "type": "string",
          "pattern": "^[1-9][0-9]{0,2}$"
        }
      },
      "required": [
        "generation",
        "elementId"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": true,
      "openWorldHint": true
    }
  },
  {
    "name": "screen_control_fill",
    "description": "Set text in a visible non-password editable field selected by inspection.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "generation": {
          "type": "string",
          "pattern": "^[a-f0-9-]{36}$"
        },
        "elementId": {
          "type": "string",
          "pattern": "^[1-9][0-9]{0,2}$"
        },
        "text": {
          "type": "string",
          "maxLength": 4096
        }
      },
      "required": [
        "generation",
        "elementId",
        "text"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "screen_control_scroll",
    "description": "Scroll an inspected visible scrollable node in one direction.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "generation": {
          "type": "string",
          "pattern": "^[a-f0-9-]{36}$"
        },
        "elementId": {
          "type": "string",
          "pattern": "^[1-9][0-9]{0,2}$"
        },
        "direction": {
          "type": "string",
          "enum": [
            "forward",
            "backward"
          ]
        }
      },
      "required": [
        "generation",
        "elementId",
        "direction"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "history_record_orientation",
    "description": "Record a new, user-requested physical device-orientation observation in local history; not human body orientation.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "history_record_location",
    "description": "Record the currently authorised Android location fix only while Serviteur is visible; refuses fixes older than 10 minutes.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "history_mark",
    "description": "Create a user-requested timestamped note in local physical history.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "label": {
          "type": "string",
          "minLength": 1,
          "maxLength": 80
        },
        "note": {
          "type": "string",
          "maxLength": 1024
        }
      },
      "required": [
        "label",
        "note"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "history_settings",
    "description": "Read current local history retention and limits.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": false
    }
  },
  {
    "name": "history_set_retention",
    "description": "Set locally stored history retention from 1 to 365 days and prune existing observations.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "days": {
          "type": "integer",
          "minimum": 1,
          "maximum": 365
        }
      },
      "required": [
        "days"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": true,
      "openWorldHint": false
    }
  }
];

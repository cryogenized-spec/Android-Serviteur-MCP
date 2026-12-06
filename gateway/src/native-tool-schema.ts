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
  }
];

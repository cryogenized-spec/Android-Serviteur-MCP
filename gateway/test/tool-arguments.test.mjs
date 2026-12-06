import assert from "node:assert/strict";
import { test } from "node:test";
import { validateArgs } from "../src/tool-arguments.ts";

test("read-only and navigation commands reject unexpected fields", () => {
  assert.equal(validateArgs("device_status", {}), true);
  assert.equal(validateArgs("browser_back", {}), true);
  for (const bad of [null, [], 1, "{}", { url: "https://example.org" }]) {
    assert.equal(validateArgs("browser_back", bad), false);
  }
});

test("browser navigation accepts HTTPS URLs and rejects unsafe or malformed input", () => {
  for (const url of ["https://example.org", "https://example.org/path?q=abc#section", "https://example.org:8443"]) {
    assert.equal(validateArgs("browser_navigate", { url }), true);
  }
  for (const url of ["http://example.org", "javascript:alert(1)", "file:///etc/passwd", "data:text/html,x", "https://user:pass@example.org", "not a URL", "", "https://example.org/" + "x".repeat(8192)]) {
    assert.equal(validateArgs("browser_navigate", { url }), false);
  }
  for (const args of [{}, { url: 42 }, { url: "https://example.org", unexpected: true }, null, []]) {
    assert.equal(validateArgs("browser_navigate", args), false);
  }
});

test("native tool inputs match declared parameter shapes", () => {
  assert.equal(validateArgs("app_open", {package:"com.example.app"}), true);
  assert.equal(validateArgs("app_open", {package:"com.example.app", command:"other"}), false);
  assert.equal(validateArgs("app_open", {package:"https://example.org"}), false);
  assert.equal(validateArgs("settings_open", {panel:"wifi"}), true);
  assert.equal(validateArgs("settings_open", {panel:"arbitrary"}), false);
  assert.equal(validateArgs("haptic_feedback", {durationMs:200}), true);
  for (const durationMs of [0, -1, 1001, 2.5, "200"]) assert.equal(validateArgs("haptic_feedback", {durationMs}), false);
  assert.equal(validateArgs("notification_post", {title:"Reminder", message:"Hello"}), true);
  assert.equal(validateArgs("notification_post", {title:" ", message:"Hello"}), false);
  assert.equal(validateArgs("notification_post", {title:"Hi", message:"x".repeat(501)}), false);
  assert.equal(validateArgs("location_get", {}), true);
  assert.equal(validateArgs("location_get", {background:true}), false);
  assert.equal(validateArgs("files_selected_read_text", {path:"/sdcard"}), false);
});

test("vault tools confine requests to ordinary relative Markdown paths", () => {
  const hash = "a".repeat(64);
  assert.equal(validateArgs("vault_list", {path:""}), true);
  assert.equal(validateArgs("vault_read", {path:"Daily Logs/2026-12-06.md"}), true);
  assert.equal(validateArgs("vault_create", {path:"Notes/New.md",text:"# Hello"}), true);
  assert.equal(validateArgs("vault_update", {path:"Notes/New.md",text:"",expectedSha256:hash}), true);
  for (const path of ["../note.md","/note.md",".obsidian/plugins/main.js","Notes//file.md","Notes/../file.md","Notes/file.js","Notes\\file.md"]) {
    assert.equal(validateArgs("vault_read", {path}), false);
  }
  assert.equal(validateArgs("vault_update", {path:"note.md",text:"new"}), false);
  assert.equal(validateArgs("vault_update", {path:"note.md",text:"new",expectedSha256:"bad"}), false);
  assert.equal(validateArgs("vault_create", {path:"note.md",text:"é".repeat(32769)}), false);
});

test("selected document chunks enforce integer offsets and bounded sizes", () => {
  assert.equal(validateArgs("files_selected_read_chunk", {offset:0,length:65536}), true);
  for (const args of [{offset:-1,length:1},{offset:0,length:65537},{offset:0.5,length:1},{offset:0,length:0},{offset:1073741825,length:1},{offset:0,length:1,path:"/sdcard"}]) {
    assert.equal(validateArgs("files_selected_read_chunk", args), false);
  }
});

test("incoming transfers validate names, offsets, hash and encoded chunk sizes", () => {
  const transferId = "12345678-1234-1234-1234-123456789abc";
  const begin = {name:"report.pdf",mimeType:"application/pdf",totalBytes:5,sha256:"a".repeat(64)};
  assert.equal(validateArgs("file_receive_begin",begin),true);
  for(const name of ["../file.pdf","/file.pdf",".."," "]) assert.equal(validateArgs("file_receive_begin",{...begin,name}),false);
  assert.equal(validateArgs("file_receive_begin",{...begin,totalBytes:134217729}),false);
  assert.equal(validateArgs("file_receive_begin",{...begin,sha256:"bad"}),false);
  assert.equal(validateArgs("file_receive_chunk",{transferId,offset:0,base64:"aGVsbG8="}),true);
  for (const base64 of ["","a","!!!!","a".repeat(87384)]) assert.equal(validateArgs("file_receive_chunk",{transferId,offset:0,base64}),false);
  assert.equal(validateArgs("file_receive_chunk",{transferId,offset:-1,base64:"YQ=="}),false);
  assert.equal(validateArgs("file_receive_finish",{transferId}),true);
  assert.equal(validateArgs("file_receive_cancel",{transferId:"bad"}),false);
  assert.equal(validateArgs("file_receive_status",{}),true);
});

test("browser viewport inputs are finite and bounded", () => {
  assert.equal(validateArgs("browser_scroll",{x:0,y:1}),true);
  for (const args of [{x:0,y:4},{x:NaN,y:0},{x:0,y:"1"},{x:0},{x:0,y:0,extra:true}]) assert.equal(validateArgs("browser_scroll",args),false);
  assert.equal(validateArgs("browser_screenshot",{}),true);
});

test("sensor requests use known keys and bounded integer windows", () => {
  assert.equal(validateArgs("sensor_read",{sensor:"accelerometer"}),true);
  assert.equal(validateArgs("sensor_read",{sensor:"unknown"}),false);
  assert.equal(validateArgs("sensor_sample",{sensor:"gyroscope",durationMs:1000,rateHz:25}),true);
  for(const args of [{sensor:"gyroscope",durationMs:3001,rateHz:25},{sensor:"gyroscope",durationMs:1000,rateHz:51},{sensor:"gyroscope",durationMs:99,rateHz:1},{sensor:"gyroscope",durationMs:1000,rateHz:1.5},{sensor:"unknown",durationMs:1000,rateHz:25},{sensor:"light",durationMs:1000,rateHz:1,background:true}]) assert.equal(validateArgs("sensor_sample",args),false);
  assert.equal(validateArgs("level_measure",{}),true);
  assert.equal(validateArgs("compass_get",{}),true);
});

test("foreground location acquisition validates provider selection", () => {
  for(const provider of ["automatic","gps","network"]) assert.equal(validateArgs("location_refresh",{provider}),true);
  for(const args of [{provider:"passive"},{provider:"gps",background:true},{},{provider:42}]) assert.equal(validateArgs("location_refresh",args),false);
  assert.equal(validateArgs("location_refresh_status",{}),true);
});

test("page controls accept only inspected element IDs and ordinary text", () => {
  const generation = "12345678-1234-1234-1234-123456789abc";
  assert.equal(validateArgs("browser_inspect",{}),true);
  assert.equal(validateArgs("browser_click",{generation,elementId:"12"}),true);
  assert.equal(validateArgs("browser_fill",{generation,elementId:"1",text:"Hello"}),true);
  for (const args of [{generation,elementId:"0"},{generation,elementId:"#password"},{generation:"bad",elementId:"1"},{generation,elementId:"1",script:"x"}]) assert.equal(validateArgs("browser_click",args),false);
  assert.equal(validateArgs("browser_fill",{generation,elementId:"1",text:"x".repeat(4097)}),false);
});

test("native app intents constrain inputs and allow draft-only sharing", () => {
  assert.equal(validateArgs("app_share_text",{text:"Hello"}),true);
  assert.equal(validateArgs("app_share_text",{text:" "}),false);
  assert.equal(validateArgs("app_compose_email",{recipient:"test@example.org",subject:"Test",body:"Hello"}),true);
  assert.equal(validateArgs("app_compose_email",{recipient:"test@example.org?bcc=x",subject:"Test",body:"Hello"}),false);
  assert.equal(validateArgs("app_view_url",{url:"https://example.org"}),true);
  for (const url of ["javascript:alert(1)","file:///etc/passwd","https://user:pass@example.org"]) assert.equal(validateArgs("app_view_url",{url}),false);
  const base = {name:"test.bin",totalBytes:1,sha256:"a".repeat(64)};
  assert.equal(validateArgs("file_receive_begin",{...base,mimeType:"application/vnd.example+json"}),true);
  assert.equal(validateArgs("file_receive_begin",{...base,mimeType:"application/test value"}),false);
});

test("activity-history tools enforce precise bounded query scopes", () => {
  for (const name of ["activity_start","activity_stop","activity_status","history_clear"]) assert.equal(validateArgs(name,{}),true);
  assert.equal(validateArgs("history_get",{sinceUnixMs:0,limit:200}),true);
  assert.equal(validateArgs("history_summary",{sinceUnixMs:1765000000000}),true);
  assert.equal(validateArgs("history_get",{sinceUnixMs:-1,limit:10}),false);
  assert.equal(validateArgs("history_get",{sinceUnixMs:0,limit:201}),false);
  assert.equal(validateArgs("history_summary",{sinceUnixMs:"0"}),false);
});

test("screen-sharing status and screenshot tools accept no extra arguments", () => {
  assert.equal(validateArgs("screen_share_status",{}),true);
  assert.equal(validateArgs("screen_share_snapshot",{}),true);
  assert.equal(validateArgs("screen_share_snapshot",{record:true}),false);
});

test("FCM wake status and registration-token retrieval have closed argument schemas", () => {
  assert.equal(validateArgs("wake_status",{}),true);
  assert.equal(validateArgs("wake_registration_token",{}),true);
  assert.equal(validateArgs("wake_registration_token",{enabled:true}),false);
});

test("tab operations enforce nonnegative tab indices", () => {
  for(const name of ["browser_tabs_list","browser_tab_new"]) assert.equal(validateArgs(name,{}),true);
  assert.equal(validateArgs("browser_tab_select",{index:0}),true);
  assert.equal(validateArgs("browser_tab_close",{index:4}),true);
  assert.equal(validateArgs("browser_tab_close",{index:-1}),false);
  assert.equal(validateArgs("browser_tab_select",{index:1.5}),false);
});

test("native app integrations use user-selected documents and bounded payloads", () => {
  assert.equal(validateArgs("app_share_selected_document",{}),true);
  assert.equal(validateArgs("app_view_selected_document",{}),true);
  assert.equal(validateArgs("app_share_selected_document",{path:"/private"}),false);
  assert.equal(validateArgs("app_dial",{number:"+27 82 123 4567"}),true);
  assert.equal(validateArgs("app_dial",{number:"*123#"}),false);
  assert.equal(validateArgs("app_sms_draft",{number:"+27821234567",text:"Hello"}),true);
  assert.equal(validateArgs("app_open_map",{latitude:-29.1,longitude:31.2}),true);
  assert.equal(validateArgs("app_open_map",{latitude:NaN,longitude:31.2}),false);
  assert.equal(validateArgs("app_open_map",{latitude:-91,longitude:31.2}),false);
});

test("locally enabled screen-control arguments are confined to inspected elements", () => {
  const generation = "12345678-1234-1234-1234-123456789abc";
  assert.equal(validateArgs("screen_control_status",{}),true);
  assert.equal(validateArgs("screen_control_inspect",{}),true);
  assert.equal(validateArgs("screen_control_click",{generation,elementId:"1"}),true);
  assert.equal(validateArgs("screen_control_fill",{generation,elementId:"2",text:"hello"}),true);
  assert.equal(validateArgs("screen_control_scroll",{generation,elementId:"3",direction:"backward"}),true);
  assert.equal(validateArgs("screen_control_scroll",{generation,elementId:"3",direction:"top"}),false);
  assert.equal(validateArgs("screen_control_fill",{generation:"bad",elementId:"2",text:"hello"}),false);
});

test("manual contextual-history controls require bounded data", () => {
  for(const tool of ["history_record_orientation","history_record_location","history_settings"]) assert.equal(validateArgs(tool,{}),true);
  assert.equal(validateArgs("history_mark",{label:"Workshop",note:"At table"}),true);
  assert.equal(validateArgs("history_mark",{label:"",note:"x"}),false);
  assert.equal(validateArgs("history_mark",{label:"x",note:"x".repeat(1025)}),false);
  assert.equal(validateArgs("history_set_retention",{days:7}),true);
  assert.equal(validateArgs("history_set_retention",{days:365}),true);
  assert.equal(validateArgs("history_set_retention",{days:0}),false);
  assert.equal(validateArgs("history_set_retention",{days:1.5}),false);
});

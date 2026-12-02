import commonjs from "@rollup/plugin-commonjs";
import nodeResolve from "@rollup/plugin-node-resolve";
import terser from "@rollup/plugin-terser";
import json from "@rollup/plugin-json";
import path from "node:path";
import url from "node:url";
import fs from "node:fs";
import { glob } from "glob";

const isWatching = !!process.env.ROLLUP_WATCH;
const flexPlugin = "com.micatechnologies.flexbarminecraft.plugin";

/** @type {import('rollup').RollupOptions} */
export default {
	input: "src/plugin.js",
	output: {
		file: `${flexPlugin}/backend/plugin.cjs`,
		format: "cjs",
		sourcemap: isWatching,
		sourcemapPathTransform: (relativeSourcePath, sourcemapPath) =>
			url.pathToFileURL(path.resolve(path.dirname(sourcemapPath), relativeSourcePath)).href,
	},
	plugins: [
		json(),
		{
			name: "watch-externals",
			buildStart() {
				this.addWatchFile(`${flexPlugin}/manifest.json`);
				for (const file of glob.sync(`${flexPlugin}/ui/*.vue`)) this.addWatchFile(file);
			},
		},
		nodeResolve({ browser: false, exportConditions: ["node"], preferBuiltins: true }),
		commonjs({ ignoreDynamicRequires: true }),
		!isWatching && terser(),
		{
			// FlexDesigner installs the native canvas module from this file.
			name: "backend-package-json",
			writeBundle() {
				const pkg = { name: "plugin-backend", version: "1.0.0", private: true, dependencies: { "@napi-rs/canvas": "*" } };
				fs.writeFileSync(path.join(flexPlugin, "backend", "package.json"), JSON.stringify(pkg, null, 2));
			},
		},
	],
	// ws loads these optional native speed-ups inside try/catch; leaving them external keeps the
	// bundle pure JS, and ws falls back to its JS implementation when they are missing.
	external: ["@napi-rs/canvas", "bufferutil", "utf-8-validate", "fs", "path", "os", "util", "https", "child_process", /^node:/],
};

// build_nuvio_aurora_prism_fx.jsx
// Creates the "Nuvio_Aurora_Prism_FX_Pro" 1920x1080 60fps effect style in Adobe After Effects.
// Run via: File -> Scripts -> Run Script File...

(function () {
    app.beginUndoGroup("Build Nuvio Aurora Prism FX");

    try {
        var COMP_NAME = "Nuvio_Aurora_Prism_FX_Pro";
        var W = 1920;
        var H = 1080;
        var FPS = 60;
        var DUR = 4.0;
        var CX = W / 2;
        var CY = H / 2;

        function setPropSafe(group, propName, value) {
            if (!group) return false;
            try {
                var p = group.property(propName);
                if (p && p.setValue) {
                    p.setValue(value);
                    return true;
                }
            } catch (e1) {}
            try {
                for (var i = 1; i <= group.numProperties; i++) {
                    var child = group.property(i);
                    if (child && child.name === propName && child.setValue) {
                        child.setValue(value);
                        return true;
                    }
                }
            } catch (e2) {}
            return false;
        }

        function setExprSafe(group, propName, expr) {
            if (!group) return false;
            try {
                var p = group.property(propName);
                if (p && p.canSetExpression) {
                    p.expression = expr;
                    return true;
                }
            } catch (e) {}
            return false;
        }

        function addEffectSafe(layer, matchName, fallbackName) {
            var fx = layer.property("ADBE Effect Parade");
            if (!fx) return null;
            try {
                return fx.addProperty(matchName);
            } catch (e1) {
                if (fallbackName) {
                    try {
                        return fx.addProperty(fallbackName);
                    } catch (e2) {}
                }
            }
            return null;
        }

        function easeKeyframes(prop, speedIn, inflIn, speedOut, inflOut) {
            if (!prop || prop.numKeys < 2) return;
            var eIn = new KeyframeEase(speedIn, inflIn);
            var eOut = new KeyframeEase(speedOut, inflOut);
            var dims = 1;
            if (prop.propertyValueType === PropertyValueType.TwoD_SPATIAL || prop.propertyValueType === PropertyValueType.TwoD) {
                dims = 2;
            } else if (prop.propertyValueType === PropertyValueType.ThreeD_SPATIAL || prop.propertyValueType === PropertyValueType.ThreeD) {
                dims = 3;
            }
            var inArr = [];
            var outArr = [];
            for (var d = 0; d < dims; d++) {
                inArr.push(eIn);
                outArr.push(eOut);
            }
            for (var k = 1; k <= prop.numKeys; k++) {
                try {
                    prop.setTemporalEaseAtKey(k, inArr, outArr);
                } catch (e) {}
            }
        }

        function addEllipseMask(layer, cx, cy, rx, ry, featherX, featherY) {
            var mask = layer.property("Masks").addProperty("Mask");
            var shape = new Shape();
            var k = 0.55228475;
            shape.vertices = [
                [cx, cy - ry],
                [cx + rx, cy],
                [cx, cy + ry],
                [cx - rx, cy]
            ];
            shape.inTangents = [
                [-rx * k, 0],
                [0, -ry * k],
                [rx * k, 0],
                [0, ry * k]
            ];
            shape.outTangents = [
                [rx * k, 0],
                [0, ry * k],
                [-rx * k, 0],
                [0, -ry * k]
            ];
            shape.closed = true;
            mask.property("Mask Path").setValue(shape);
            mask.property("Mask Feather").setValue([featherX, featherY]);
            return mask;
        }

        for (var i = app.project.numItems; i >= 1; i--) {
            var existing = app.project.item(i);
            if (existing instanceof CompItem && existing.name === COMP_NAME) {
                existing.remove();
            }
        }

        var comp = app.project.items.addComp(COMP_NAME, W, H, 1.0, DUR, FPS);
        comp.bgColor = [0.008, 0.012, 0.032];
        comp.motionBlur = true;

        // =========================================================================
        // 1. BG_Aurora_Gradient (Deep Obsidian Aurora — clean cinema contrast)
        // =========================================================================
        var bg = comp.layers.addSolid([0.008, 0.012, 0.032], "BG_Aurora_Gradient", W, H, 1.0, DUR);
        var grad = addEffectSafe(bg, "ADBE 4ColorGradient", "4-Color Gradient");
        if (grad) {
            setPropSafe(grad, "Point 1", [260, 180]);
            setPropSafe(grad, "Color 1", [0.008, 0.018, 0.052, 1]);
            setPropSafe(grad, "Point 2", [1660, 220]);
            setPropSafe(grad, "Color 2", [0.012, 0.072, 0.118, 1]);
            setPropSafe(grad, "Point 3", [1560, 920]);
            setPropSafe(grad, "Color 3", [0.068, 0.016, 0.118, 1]);
            setPropSafe(grad, "Point 4", [300, 900]);
            setPropSafe(grad, "Color 4", [0.006, 0.008, 0.024, 1]);
            setPropSafe(grad, "Blend", 125);
            setExprSafe(grad, "Point 2", "value + [Math.sin(time * 0.85) * 140, Math.cos(time * 0.65) * 80]");
            setExprSafe(grad, "Point 3", "value + [Math.cos(time * 0.75) * 160, Math.sin(time * 1.05) * 90]");
        }

        // =========================================================================
        // 2. BG_Volumetric_GodRays (Rich Cyan/Violet Aurora Shafts Behind Logo)
        // =========================================================================
        var rays = comp.layers.addSolid([0.02, 0.04, 0.08], "BG_Volumetric_GodRays", W, H, 1.0, DUR);
        rays.blendingMode = BlendingMode.ADD;
        rays.property("Opacity").setValue(48);
        addEllipseMask(rays, CX, CY, 780, 460, 380, 260);

        var fn = addEffectSafe(rays, "ADBE Fractal Noise", "Fractal Noise");
        if (fn) {
            setPropSafe(fn, "Contrast", 168);
            setPropSafe(fn, "Brightness", -42);
            setExprSafe(fn, "Evolution", "time * 95");
        }
        var tri = addEffectSafe(rays, "ADBE Tritone", "Tritone");
        if (tri) {
            setPropSafe(tri, "Highlights", [0.16, 0.90, 1.0, 1]);
            setPropSafe(tri, "Midtones", [0.36, 0.12, 0.78, 1]);
            setPropSafe(tri, "Shadows", [0.0, 0.0, 0.0, 1]);
        }
        var rfb = addEffectSafe(rays, "CC Radial Fast Blur", "CC Radial Fast Blur");
        if (rfb) {
            setPropSafe(rfb, "Center", [CX, CY]);
            setPropSafe(rfb, "Amount", 72);
            setExprSafe(rfb, "Amount", "58 + Math.sin(time * 1.6) * 16");
        }

        // =========================================================================
        // 3. FX_Diamond_Sparkles (24 Native Cyan/White/Violet 4-Point Sparkles!)
        // =========================================================================
        var sparkColors = [
            [0.32, 0.94, 1.0],
            [0.86, 0.97, 1.0],
            [0.78, 0.36, 1.0],
            [1.0, 1.0, 1.0]
        ];
        var sparkCoords = [
            [420, 280, 22, 0.25], [640, 210, 16, 0.55], [960, 190, 20, 0.35],
            [1280, 230, 18, 0.85], [1540, 310, 24, 0.45], [340, 520, 15, 0.75],
            [1610, 540, 18, 0.95], [460, 810, 20, 0.40], [740, 860, 14, 0.90],
            [1150, 840, 22, 0.60], [1480, 780, 16, 0.30], [820, 320, 18, 0.42],
            [1120, 340, 15, 0.72], [580, 710, 17, 0.50], [1340, 690, 19, 1.05],
            [520, 410, 26, 0.38], [690, 640, 20, 0.62], [1020, 430, 16, 0.98],
            [1230, 460, 24, 1.15], [1410, 470, 18, 1.25], [880, 720, 14, 0.80],
            [1680, 420, 15, 0.58], [260, 690, 16, 0.68], [1040, 280, 14, 1.10]
        ];
        var sparksLayer = comp.layers.addShape();
        sparksLayer.name = "FX_Diamond_Sparkles";
        sparksLayer.blendingMode = BlendingMode.ADD;
        var spRoot = sparksLayer.property("Contents");
        for (var si = 0; si < sparkCoords.length; si++) {
            var scData = sparkCoords[si];
            var sg = spRoot.addProperty("ADBE Vector Group");
            sg.name = "Spark_" + si;
            var sgc = sg.property("Contents");
            var spStar = sgc.addProperty("ADBE Vector Shape - Star");
            spStar.property("Type").setValue(1);
            spStar.property("Points").setValue(4);
            spStar.property("Outer Radius").setValue(scData[2]);
            spStar.property("Inner Radius").setValue(scData[2] * 0.14);
            var spFill = sgc.addProperty("ADBE Vector Graphic - Fill");
            spFill.property("Color").setValue(sparkColors[si % sparkColors.length]);
            var sTr = sg.property("Transform");
            sTr.property("Position").setValue([scData[0] - CX, scData[1] - CY]);
            var phase = scData[3];
            sTr.property("Scale").expression =
                "var t = Math.sin((time + " + phase + ") * 3.4) * 0.5 + 0.5; var v = (t * t) * 115; [v, v];";
            sTr.property("Rotation").expression = "time * " + (18 + (si % 5) * 9);
        }
        var spGlow = addEffectSafe(sparksLayer, "ADBE Glo2", "Glow");
        if (spGlow) {
            setPropSafe(spGlow, "Glow Threshold", 150);
            setPropSafe(spGlow, "Glow Radius", 20);
            setPropSafe(spGlow, "Glow Intensity", 0.95);
        }

        // =========================================================================
        // 4. Dual Crisp Energy Shockwave Rings (Cyan + Orchid Violet)
        // =========================================================================
        function createShockRing(name, colorRgb, strokeWidth, startT, endT, maxScale) {
            var sl = comp.layers.addShape();
            sl.name = name;
            sl.blendingMode = BlendingMode.ADD;
            sl.property("Position").setValue([CX, CY]);
            var grp = sl.property("Contents").addProperty("ADBE Vector Group");
            var c = grp.property("Contents");
            var ell = c.addProperty("ADBE Vector Shape - Ellipse");
            ell.property("Size").setValue([200, 200]);
            var st = c.addProperty("ADBE Vector Graphic - Stroke");
            st.property("Color").setValue(colorRgb);
            var swProp = st.property("Stroke Width");
            swProp.setValueAtTime(startT, strokeWidth);
            swProp.setValueAtTime(endT, 1.0);

            var sc = sl.property("Scale");
            sc.setValueAtTime(startT, [16, 16]);
            sc.setValueAtTime(endT, [maxScale, maxScale]);
            easeKeyframes(sc, 0, 20, 0, 82);

            var op = sl.property("Opacity");
            op.setValueAtTime(startT, 0);
            op.setValueAtTime(startT + 0.08, 85);
            op.setValueAtTime(endT, 0);

            var gl = addEffectSafe(sl, "ADBE Glo2", "Glow");
            if (gl) {
                setPropSafe(gl, "Glow Threshold", 160);
                setPropSafe(gl, "Glow Radius", 26);
                setPropSafe(gl, "Glow Intensity", 0.85);
            }
            return sl;
        }

        createShockRing("FX_Shockwave_Cyan", [0.18, 0.92, 1.0], 7, 0.32, 1.65, 820);
        createShockRing("FX_Shockwave_Violet", [0.80, 0.28, 1.0], 5, 0.48, 1.85, 680);

        // =========================================================================
        // 5. FX_Prismatic_Star_Core (Delicate 4-Point Optical Flare Behind Play)
        // =========================================================================
        var star = comp.layers.addShape();
        star.name = "FX_Prismatic_Star_Core";
        star.blendingMode = BlendingMode.ADD;
        star.property("Position").setValue([CX, CY]);
        var sGrp = star.property("Contents").addProperty("ADBE Vector Group");
        var sC = sGrp.property("Contents");
        var sPath = sC.addProperty("ADBE Vector Shape - Star");
        sPath.property("Type").setValue(1); // Star
        sPath.property("Points").setValue(4);
        sPath.property("Outer Radius").setValue(220);
        sPath.property("Inner Radius").setValue(12);
        var sFill = sC.addProperty("ADBE Vector Graphic - Fill");
        sFill.property("Color").setValue([0.66, 0.95, 1.0]);
        star.property("Rotation").expression = "time * 24";
        var sOp = star.property("Opacity");
        sOp.setValueAtTime(0.0, 0);
        sOp.setValueAtTime(0.42, 78);
        sOp.setValueAtTime(0.95, 22);
        sOp.setValueAtTime(1.45, 0);
        var sSc = star.property("Scale");
        sSc.setValueAtTime(0.0, [20, 20]);
        sSc.setValueAtTime(0.42, [155, 155]);
        sSc.setValueAtTime(1.25, [70, 70]);
        var sGlow = addEffectSafe(star, "ADBE Glo2", "Glow");
        if (sGlow) {
            setPropSafe(sGlow, "Glow Threshold", 170);
            setPropSafe(sGlow, "Glow Radius", 34);
            setPropSafe(sGlow, "Glow Intensity", 0.9);
        }

        // =========================================================================
        // 6. FX_Prism_Play_Emblem (CORRECT top-to-bottom stack! Core -> Cutout -> Outer)
        // =========================================================================
        var playLayer = comp.layers.addShape();
        playLayer.name = "FX_Prism_Play_Emblem";
        playLayer.threeDLayer = true;
        playLayer.motionBlur = true;

        var contents = playLayer.property("Contents");

        // Top (index 1): Sparkling White Diamond Core Play Triangle
        var coreGrp = contents.addProperty("ADBE Vector Group");
        coreGrp.name = "DiamondCore";
        var crC = coreGrp.property("Contents");
        var crTri = crC.addProperty("ADBE Vector Shape - Star");
        crTri.property("Type").setValue(2); // Polygon
        crTri.property("Points").setValue(3);
        crTri.property("Outer Radius").setValue(34);
        crTri.property("Outer Roundness").setValue(18);
        crTri.property("Rotation").setValue(90);
        var crFill = crC.addProperty("ADBE Vector Graphic - Fill");
        crFill.property("Color").setValue([0.96, 0.99, 1.0]);

        // Middle (index 2): Clean Dark Obsidian Cutout Hole
        var cutGrp = contents.addProperty("ADBE Vector Group");
        cutGrp.name = "InnerCutout";
        var cC = cutGrp.property("Contents");
        var cTri = cC.addProperty("ADBE Vector Shape - Star");
        cTri.property("Type").setValue(2);
        cTri.property("Points").setValue(3);
        cTri.property("Outer Radius").setValue(72);
        cTri.property("Outer Roundness").setValue(22);
        cTri.property("Rotation").setValue(90);
        var cFill = cC.addProperty("ADBE Vector Graphic - Fill");
        cFill.property("Color").setValue([0.010, 0.016, 0.042]);

        // Bottom (index 3): Vibrant Cyan->Violet Outer Faceted Play Gem
        var pGrp = contents.addProperty("ADBE Vector Group");
        pGrp.name = "OuterPlayGem";
        var pC = pGrp.property("Contents");
        var pTri = pC.addProperty("ADBE Vector Shape - Star");
        pTri.property("Type").setValue(2);
        pTri.property("Points").setValue(3);
        pTri.property("Outer Radius").setValue(152);
        pTri.property("Outer Roundness").setValue(28);
        pTri.property("Rotation").setValue(90);

        var pFill = pC.addProperty("ADBE Vector Graphic - Fill");
        pFill.property("Color").setValue([0.16, 0.72, 1.0]);
        var pFillCol = pFill.property("Color");
        pFillCol.setValueAtTime(0.0, [0.10, 0.88, 1.0]);
        pFillCol.setValueAtTime(1.2, [0.34, 0.44, 1.0]);
        pFillCol.setValueAtTime(2.6, [0.74, 0.28, 1.0]);
        pFillCol.setValueAtTime(4.0, [0.12, 0.86, 1.0]);

        var pStroke = pC.addProperty("ADBE Vector Graphic - Stroke");
        pStroke.property("Color").setValue([0.82, 0.96, 1.0]);
        pStroke.property("Stroke Width").setValue(6);

        var pPos = playLayer.property("Position");
        pPos.setValueAtTime(0.0, [CX, CY, -500]);
        pPos.setValueAtTime(0.45, [CX, CY, 0]);
        pPos.setValueAtTime(0.80, [CX, CY, 0]);
        pPos.setValueAtTime(1.50, [600, CY, 0]);
        easeKeyframes(pPos, 0, 30, 0, 80);

        var pSc = playLayer.property("Scale");
        pSc.setValueAtTime(0.0, [28, 28, 28]);
        pSc.setValueAtTime(0.42, [118, 118, 118]);
        pSc.setValueAtTime(0.75, [104, 104, 104]);
        pSc.setValueAtTime(1.50, [100, 100, 100]);
        easeKeyframes(pSc, 0, 25, 0, 75);

        var pRotY = playLayer.property("Y Rotation");
        pRotY.setValueAtTime(0.0, -210);
        pRotY.setValueAtTime(0.65, 16);
        pRotY.setValueAtTime(1.05, -20);
        pRotY.setValueAtTime(1.60, 0);
        easeKeyframes(pRotY, 0, 25, 0, 80);

        var pBev = addEffectSafe(playLayer, "ADBE Bevel Alpha", "Bevel Alpha");
        if (pBev) {
            setPropSafe(pBev, "Edge Thickness", 6);
            setPropSafe(pBev, "Light Intensity", 0.95);
            setPropSafe(pBev, "Light Angle", -45);
        }
        var pSweep = addEffectSafe(playLayer, "CC Light Sweep", "CC Light Sweep");
        if (pSweep) {
            setPropSafe(pSweep, "Direction", -32);
            setPropSafe(pSweep, "Width", 72);
            setPropSafe(pSweep, "Sweep Intensity", 78);
            setPropSafe(pSweep, "Edge Intensity", 48);
            setExprSafe(pSweep, "Center", "[linear(time % 2.4, 0.2, 1.8, 420, 1500), 540]");
        }
        var plGlow = addEffectSafe(playLayer, "ADBE Glo2", "Glow");
        if (plGlow) {
            setPropSafe(plGlow, "Glow Threshold", 205);
            setPropSafe(plGlow, "Glow Radius", 24);
            setPropSafe(plGlow, "Glow Intensity", 0.55);
        }

        // =========================================================================
        // 7. TXT_Nuvio_Hero (Razor-Sharp 3D Typography + Bevel + Light Sweep)
        // =========================================================================
        var txt = comp.layers.addText("nuvio");
        txt.name = "TXT_Nuvio_Hero";
        txt.threeDLayer = true;
        txt.motionBlur = true;
        var tdProp = txt.property("ADBE Text Properties").property("ADBE Text Document");
        var td = tdProp.value;
        td.fontSize = 232;
        td.fillColor = [0.92, 0.97, 1.0];
        td.strokeColor = [0.22, 0.86, 1.0];
        td.strokeWidth = 3;
        td.applyStroke = true;
        td.justification = ParagraphJustification.CENTER_JUSTIFY;
        td.tracking = 45;
        try { td.font = "SegoeUI-Bold"; } catch (eFont) {}
        tdProp.setValue(td);

        var tPos = txt.property("Position");
        tPos.setValueAtTime(0.85, [1340, CY + 62, 160]);
        tPos.setValueAtTime(1.60, [1140, CY + 62, 0]);
        easeKeyframes(tPos, 0, 20, 0, 85);

        var tOp = txt.property("Opacity");
        tOp.setValueAtTime(0.82, 0);
        tOp.setValueAtTime(1.22, 100);

        var tRotY = txt.property("Y Rotation");
        tRotY.setValueAtTime(0.85, 38);
        tRotY.setValueAtTime(1.60, 0);
        easeKeyframes(tRotY, 0, 20, 0, 85);

        var tBev = addEffectSafe(txt, "ADBE Bevel Alpha", "Bevel Alpha");
        if (tBev) {
            setPropSafe(tBev, "Edge Thickness", 4);
            setPropSafe(tBev, "Light Intensity", 0.85);
            setPropSafe(tBev, "Light Angle", -35);
        }
        var tSweep = addEffectSafe(txt, "CC Light Sweep", "CC Light Sweep");
        if (tSweep) {
            setPropSafe(tSweep, "Direction", -28);
            setPropSafe(tSweep, "Width", 90);
            setPropSafe(tSweep, "Sweep Intensity", 82);
            setPropSafe(tSweep, "Edge Intensity", 50);
            setExprSafe(tSweep, "Center", "[linear((time + 0.4) % 2.4, 0.9, 2.2, 650, 1620), 540]");
        }
        var tDrop = addEffectSafe(txt, "ADBE Drop Shadow", "Drop Shadow");
        if (tDrop) {
            setPropSafe(tDrop, "Opacity", 200);
            setPropSafe(tDrop, "Distance", 12);
            setPropSafe(tDrop, "Softness", 20);
        }
        var tGlow = addEffectSafe(txt, "ADBE Glo2", "Glow");
        if (tGlow) {
            setPropSafe(tGlow, "Glow Threshold", 225);
            setPropSafe(tGlow, "Glow Radius", 18);
            setPropSafe(tGlow, "Glow Intensity", 0.35);
        }

        // =========================================================================
        // 8. ADJ_Master_Aurora_Grade (Clean Cinema Polish — ZERO white blowout!)
        // =========================================================================
        var adj = comp.layers.addSolid([1, 1, 1], "ADJ_Master_Aurora_Grade", W, H, 1.0, DUR);
        adj.adjustmentLayer = true;

        var tdFx = addEffectSafe(adj, "ADBE Turbulent Displace", "Turbulent Displace");
        if (tdFx) {
            var amt = tdFx.property("Amount");
            if (amt) {
                amt.setValueAtTime(0.0, 0);
                amt.setValueAtTime(0.36, 20);
                amt.setValueAtTime(0.85, 0);
            }
            setPropSafe(tdFx, "Size", 70);
        }
        var vib = addEffectSafe(adj, "ADBE Vibrance", "Vibrance");
        if (vib) {
            setPropSafe(vib, "Vibrance", 22);
            setPropSafe(vib, "Saturation", 6);
        }
        var masterGlow = addEffectSafe(adj, "ADBE Glo2", "Glow");
        if (masterGlow) {
            setPropSafe(masterGlow, "Glow Threshold", 235);
            setPropSafe(masterGlow, "Glow Radius", 28);
            setPropSafe(masterGlow, "Glow Intensity", 0.30);
        }

        comp.time = 1.85;
        comp.openInViewer();

        var outFolder = new Folder("F:/MyGithub/NuvioTV-Fast/design/after_effects");
        if (!outFolder.exists) outFolder.create();
        app.project.save(new File("F:/MyGithub/NuvioTV-Fast/design/after_effects/Nuvio_Aurora_Prism_FX.aep"));
    } catch (err) {
        alert("Lỗi khi tạo hiệu ứng: " + err.toString() + " (dòng " + err.line + ")");
    } finally {
        app.endUndoGroup();
    }
})();

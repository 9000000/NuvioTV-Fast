// build_nuvio_gold_eclipse_fx.jsx
// "Nuvio Liquid Gold Eclipse" — 1920x1080 60fps cinema intro using EXACT Nuvio Bezier curves!
// Solar Eclipse Corona + Rotating Brushed-Gold Astrolabe Arcs + Anamorphic Amber Lens Flare +
// Molten Gold Faceted Play Emblem + Per-Letter 3D Kinetic "nuvio" (dotless i) + Champagne Embers.

(function () {
    var DATA = {"symbolOffsetX":-439.24,"symbol":{"Play":{"v":[[-24.02,-22.27],[-8.42,-31.28],[30.22,-9.01],[30.22,9.01],[-8.42,31.28],[-24.02,22.27],[-24.02,-22.27]],"i":[[0.0,0.0],[-6.94,-3.99],[-12.88,-7.43],[6.94,-4.0],[12.88,-7.43],[0.0,8.0],[0.0,14.84]],"o":[[0.0,-8.0],[12.88,7.43],[6.94,4.0],[-12.88,7.43],[-6.94,3.99],[0.0,-14.84],[0.0,0.0]],"c":true},"Upper fold":{"v":[[-130.19,-156.21],[-104.69,-153.61],[-42.13,-137.97],[39.39,-73.2],[52.97,-42.94],[-141.24,-120.76],[-130.19,-156.21]],"i":[[0.0,0.0],[-9.9,-1.46],[-22.02,-8.15],[-18.24,-33.17],[-4.28,-10.03],[34.0,-3.08],[-6.92,9.75]],"o":[[6.86,0.39],[18.4,2.86],[31.99,11.81],[6.01,9.6],[-37.82,-86.33],[0.0,-13.13],[0.0,0.0]],"c":true},"Lower fold":{"v":[[-122.91,165.48],[-116.05,81.23],[-60.56,-8.9],[-60.56,28.46],[-76.93,183.95],[-122.91,165.48]],"i":[[0.0,0.0],[-7.88,32.57],[-31.77,27.0],[0.0,-12.45],[-7.79,-35.93],[12.32,12.02]],"o":[[-1.29,-20.59],[7.49,-31.38],[0.0,12.45],[-32.1,53.09],[-17.0,0.43],[0.0,0.0]],"c":true},"Aqua":{"v":[[-130.19,-156.21],[-46.9,-175.48],[162.24,-54.72],[172.67,-47.21],[122.11,-49.24],[52.97,-42.94],[39.39,-73.2],[-42.13,-137.97],[-104.69,-153.61],[-130.19,-156.21]],"i":[[0.0,0.0],[-30.28,-17.48],[-69.72,-40.25],[-3.1,-2.8],[15.62,-0.12],[20.98,-4.1],[6.01,9.6],[31.99,11.81],[18.4,2.86],[6.86,0.39]],"o":[[17.53,-26.19],[69.71,40.25],[3.98,2.3],[-18.01,-1.54],[-24.79,0.06],[-4.28,-10.03],[-18.24,-33.17],[-22.02,-8.15],[-9.9,-1.46],[0.0,0.0]],"c":true},"Iris":{"v":[[171.52,-48.16],[162.24,54.72],[-46.9,175.48],[-122.91,165.48],[-116.05,81.23],[-60.56,-8.9],[-60.56,55.61],[-22.02,77.82],[74.2,22.25],[74.2,-22.25],[37.27,-43.57],[90.17,-51.88],[171.52,-48.16]],"i":[[0.0,0.0],[38.97,-22.5],[69.71,-40.25],[19.99,19.56],[-7.88,32.57],[-31.77,27.0],[0.0,-21.51],[-17.25,9.95],[-32.08,18.52],[17.14,9.91],[12.32,7.1],[-19.11,0.75],[-29.94,-3.63]],"o":[[31.97,27.03],[-69.72,40.25],[-25.7,14.82],[-1.29,-20.59],[7.49,-31.38],[0.0,21.51],[0.0,20.0],[32.08,-18.52],[17.14,-9.91],[-12.32,-7.1],[15.81,-4.91],[25.29,-0.97],[0.0,0.0]],"c":true},"Indigo":{"v":[[-122.18,166.19],[-141.24,120.76],[-141.24,-120.76],[-129.45,-157.31],[48.81,-53.39],[56.05,-33.04],[-22.15,-78.16],[-60.56,-55.61],[-60.56,-3.96],[-115.22,95.16],[-122.18,166.19]],"i":[[0.0,0.0],[0.0,18.5],[0.0,80.51],[-7.53,10.4],[-26.59,-85.0],[-3.51,-7.65],[26.07,15.04],[0.0,-19.8],[0.0,-17.22],[6.9,-33.47],[-0.42,-17.22]],"o":[[-11.67,-11.21],[0.0,-80.51],[0.0,-13.77],[55.44,2.91],[1.51,4.73],[-26.07,-15.04],[-17.34,-10.03],[0.0,17.22],[-31.83,26.57],[-5.91,28.63],[0.0,0.0]],"c":true}},"letters":{"N":[{"v":[[-173.35,-20.92],[-173.35,47.44],[-171.78,51.18],[-167.27,52.49],[-136.91,52.49],[-131.96,51.18],[-130.6,47.44],[-130.6,-19.06],[-122.96,-40.72],[-100.91,-48.19],[-78.65,-40.72],[-70.99,-19.06],[-70.99,47.44],[-69.42,51.18],[-64.92,52.49],[-34.55,52.49],[-29.6,51.18],[-28.25,47.44],[-28.25,-20.92],[-37.25,-54.17],[-62.45,-74.34],[-100.01,-80.88],[-138.25,-74.16],[-164.13,-53.98],[-173.35,-20.92]],"i":[[0.0,0.0],[0.0,-22.79],[-1.12,-0.74],[-2.03,0.0],[-10.12,0.0],[-1.12,0.94],[0.0,1.68],[0.0,22.17],[-5.17,5.05],[-9.67,0.0],[-5.17,-5.04],[0.0,-9.34],[0.0,-22.16],[-1.12,-0.74],[-2.02,0.0],[-10.12,0.0],[-1.12,0.94],[0.0,1.68],[0.0,22.79],[6.08,8.97],[10.8,4.48],[14.18,0.0],[11.02,-4.48],[6.08,-8.97],[0.0,-13.08]],"o":[[0.0,22.79],[0.0,1.68],[0.9,0.94],[10.12,0.0],[2.25,0.0],[0.91,-0.74],[0.0,-22.16],[0.0,-9.34],[4.95,-5.04],[9.67,0.0],[5.18,5.05],[0.0,22.17],[0.0,1.68],[0.9,0.94],[10.12,0.0],[2.25,0.0],[0.9,-0.74],[0.0,-22.79],[0.0,-13.27],[-6.08,-8.97],[-10.8,-4.3],[-14.63,0.0],[-11.02,4.48],[-6.08,8.97],[0.0,0.0]],"c":true}],"U":[{"v":[[1.0,-73.22],[1.0,-3.73],[9.99,28.95],[34.74,48.57],[72.09,55.11],[111.0,48.39],[136.87,28.58],[146.1,-4.11],[146.1,-73.22],[144.75,-77.15],[139.8,-78.27],[109.43,-78.27],[104.93,-77.15],[103.35,-73.22],[103.35,-6.72],[95.71,14.95],[73.43,22.6],[51.39,14.95],[43.74,-6.72],[43.74,-73.22],[42.39,-77.15],[37.44,-78.27],[7.07,-78.27],[2.57,-77.15],[1.0,-73.22]],"i":[[0.0,0.0],[0.0,-23.17],[-6.08,-8.78],[-10.57,-4.3],[-14.18,0.0],[-11.25,4.48],[-6.08,8.78],[0.0,12.88],[0.0,23.04],[0.9,0.93],[2.26,0.0],[10.12,0.0],[0.9,-0.75],[0.0,-1.69],[0.0,-22.17],[5.17,-5.05],[9.67,0.0],[4.94,5.04],[0.0,9.52],[0.0,22.16],[0.9,0.93],[2.25,0.0],[10.12,0.0],[0.9,-0.75],[0.0,-1.69]],"o":[[0.0,23.15],[0.0,13.08],[5.85,8.77],[10.57,4.3],[14.63,0.0],[11.02,-4.3],[6.08,-8.77],[0.0,-23.04],[0.0,-1.69],[-1.12,-0.75],[-10.12,0.0],[-2.02,0.0],[-1.13,0.93],[0.0,22.16],[0.0,9.52],[-5.18,5.04],[-9.67,0.0],[-5.18,-5.05],[0.0,-22.17],[0.0,-1.69],[-1.12,-0.75],[-10.12,0.0],[-2.03,0.0],[-1.12,0.93],[0.0,0.0]],"c":true}],"V":[{"v":[[160.95,-72.29],[234.06,46.32],[239.68,53.8],[244.63,56.04],[250.04,53.8],[255.43,46.32],[328.09,-72.29],[329.44,-75.65],[324.27,-78.27],[293.67,-78.27],[287.16,-77.15],[282.65,-72.29],[245.53,-8.22],[207.74,-72.29],[203.46,-77.15],[196.94,-78.27],[164.99,-78.27],[159.83,-75.47],[160.95,-72.29]],"i":[[0.0,0.0],[-24.37,-39.54],[-1.57,-1.31],[-1.8,0.0],[-1.58,1.49],[-2.02,3.55],[-24.21,39.54],[0.0,0.93],[3.37,0.0],[10.21,0.0],[1.57,-0.75],[1.57,-2.43],[12.37,-21.36],[12.59,21.36],[1.58,0.93],[2.92,0.0],[10.65,0.0],[0.0,-1.87],[-0.67,-1.12]],"o":[[24.36,39.54],[2.25,3.55],[1.58,1.49],[2.02,0.0],[1.57,-1.31],[24.22,-39.54],[0.9,-1.31],[0.0,-1.69],[-10.2,0.0],[-2.92,0.0],[-1.57,0.93],[-12.37,21.36],[-12.59,-21.36],[-1.35,-2.43],[-1.57,-0.75],[-10.65,0.0],[-3.37,0.0],[0.0,0.93],[0.0,0.0]],"c":true}],"I":[{"v":[[344.07,-73.22],[344.07,47.44],[345.64,51.18],[350.15,52.49],[380.51,52.49],[385.47,51.18],[386.82,47.44],[386.82,-73.22],[385.47,-77.15],[380.51,-78.27],[350.15,-78.27],[345.64,-77.15],[344.07,-73.22]],"i":[[0.0,0.0],[0.0,-40.22],[-1.12,-0.74],[-2.02,0.0],[-10.12,0.0],[-1.12,0.94],[0.0,1.68],[0.0,40.22],[0.9,0.93],[2.25,0.0],[10.12,0.0],[0.9,-0.75],[0.0,-1.69]],"o":[[0.0,40.22],[0.0,1.68],[0.9,0.94],[10.12,0.0],[2.25,0.0],[0.9,-0.74],[0.0,-40.22],[0.0,-1.69],[-1.12,-0.75],[-10.12,0.0],[-2.02,0.0],[-1.12,0.93],[0.0,0.0]],"c":true}],"O":[{"v":[[410.43,-12.52],[421.45,22.42],[451.6,46.51],[494.8,55.11],[539.11,46.32],[569.49,22.22],[580.28,-12.89],[569.49,-48.01],[539.11,-72.29],[495.25,-80.88],[451.6,-72.11],[421.45,-47.82]],"i":[[0.0,-13.26],[-7.42,-10.27],[-12.83,-5.79],[-15.98,0.0],[-13.04,5.8],[-7.43,10.28],[0.0,13.27],[7.2,10.28],[12.83,5.79],[16.41,0.0],[12.82,-5.79],[7.2,-10.27]],"o":[[0.0,13.08],[7.2,10.27],[12.82,5.79],[16.41,0.0],[12.83,-5.79],[7.2,-10.27],[0.0,-13.08],[-7.43,-10.27],[-12.82,-5.79],[-16.2,0.0],[-12.83,5.8],[-7.42,10.27]],"c":true},{"v":[[454.53,-12.7],[459.93,-31.38],[474.32,-43.9],[495.25,-48.19],[516.17,-43.9],[530.79,-31.38],[536.19,-12.7],[530.79,5.79],[515.94,18.12],[495.02,22.6],[474.32,18.12],[459.93,5.79]],"i":[[0.0,6.91],[-3.61,5.41],[-6.07,3.0],[-7.88,0.0],[-6.3,-2.79],[-3.61,-5.41],[0.0,-7.1],[3.6,-5.41],[6.3,-2.79],[7.64,0.0],[6.08,3.0],[3.37,5.41]],"o":[[0.0,-7.1],[3.37,-5.41],[6.08,-2.79],[7.64,0.0],[6.08,3.0],[3.6,5.41],[0.0,6.91],[-3.61,5.41],[-6.3,3.0],[-7.65,0.0],[-6.07,-2.79],[-3.61,-5.41]],"c":true}]}};

    app.beginUndoGroup("Build Nuvio Gold Eclipse FX");

    try {
        var COMP_NAME = "Nuvio_Gold_Eclipse_FX";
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
                    var ch = group.property(i);
                    if (ch && ch.name === propName && ch.setValue) {
                        ch.setValue(value);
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
            try { return fx.addProperty(matchName); } catch (e1) {}
            if (fallbackName) {
                try { return fx.addProperty(fallbackName); } catch (e2) {}
            }
            return null;
        }

        function easeProp(prop, inflIn, inflOut) {
            if (!prop || prop.numKeys < 2) return;
            var eIn = new KeyframeEase(0, inflIn);
            var eOut = new KeyframeEase(0, inflOut);
            var dims = 1;
            var pvt = prop.propertyValueType;
            if (pvt === PropertyValueType.TwoD_SPATIAL || pvt === PropertyValueType.TwoD) dims = 2;
            else if (pvt === PropertyValueType.ThreeD_SPATIAL || pvt === PropertyValueType.ThreeD) dims = 3;
            var ia = [], oa = [];
            for (var d = 0; d < dims; d++) { ia.push(eIn); oa.push(eOut); }
            for (var k = 1; k <= prop.numKeys; k++) {
                try { prop.setTemporalEaseAtKey(k, ia, oa); } catch (e) {}
            }
        }

        function makeShapeFromData(sd, offsetX, offsetY) {
            var s = new Shape();
            var ox = offsetX || 0;
            var oy = offsetY || 0;
            var vs = [];
            for (var i = 0; i < sd.v.length; i++) {
                vs.push([sd.v[i][0] + ox, sd.v[i][1] + oy]);
            }
            s.vertices = vs;
            s.inTangents = sd.i;
            s.outTangents = sd.o;
            s.closed = true;
            return s;
        }

        function addEllipseMask(layer, cx, cy, rx, ry, fx, fy) {
            var m = layer.property("Masks").addProperty("Mask");
            var sh = new Shape();
            var k = 0.55228475;
            sh.vertices = [[cx, cy - ry], [cx + rx, cy], [cx, cy + ry], [cx - rx, cy]];
            sh.inTangents = [[-rx*k, 0], [0, -ry*k], [rx*k, 0], [0, ry*k]];
            sh.outTangents = [[rx*k, 0], [0, ry*k], [-rx*k, 0], [0, -ry*k]];
            sh.closed = true;
            m.property("Mask Path").setValue(sh);
            m.property("Mask Feather").setValue([fx, fy]);
            return m;
        }

        // Remove previous copy of COMP_NAME if present
        for (var i = app.project.numItems; i >= 1; i--) {
            var it = app.project.item(i);
            if (it instanceof CompItem && it.name === COMP_NAME) it.remove();
        }

        var comp = app.project.items.addComp(COMP_NAME, W, H, 1.0, DUR, FPS);
        comp.bgColor = [0.016, 0.012, 0.008];
        comp.motionBlur = true;

        // =========================================================================
        // 1. BG_Obsidian_Bronze (Luxury Warm Espresso-Obsidian Radial Backdrop)
        // =========================================================================
        var bg = comp.layers.addSolid([0.015, 0.011, 0.007], "BG_Obsidian_Bronze", W, H, 1.0, DUR);
        var bgRamp = addEffectSafe(bg, "ADBE Ramp", "Gradient Ramp");
        if (bgRamp) {
            setPropSafe(bgRamp, "Ramp Shape", 2); // Radial
            setPropSafe(bgRamp, "Start of Ramp", [CX, CY]);
            setPropSafe(bgRamp, "Start Color", [0.13, 0.085, 0.025, 1]);
            setPropSafe(bgRamp, "End of Ramp", [CX + 780, CY + 520]);
            setPropSafe(bgRamp, "End Color", [0.010, 0.008, 0.005, 1]);
            setPropSafe(bgRamp, "Ramp Scatter", 45);
        }

        // =========================================================================
        // 2. BG_Solar_Corona_Rays (Rotating Molten-Gold Volumetric Corona)
        // =========================================================================
        var corona = comp.layers.addSolid([0.02, 0.015, 0.005], "BG_Solar_Corona_Rays", W, H, 1.0, DUR);
        corona.blendingMode = BlendingMode.ADD;
        corona.property("Opacity").setValue(52);
        addEllipseMask(corona, CX, CY, 680, 440, 360, 260);

        var cfn = addEffectSafe(corona, "ADBE Fractal Noise", "Fractal Noise");
        if (cfn) {
            setPropSafe(cfn, "Contrast", 180);
            setPropSafe(cfn, "Brightness", -52);
            setExprSafe(cfn, "Evolution", "time * 85");
        }
        var ctri = addEffectSafe(corona, "ADBE Tritone", "Tritone");
        if (ctri) {
            setPropSafe(ctri, "Highlights", [1.0, 0.86, 0.44, 1]);
            setPropSafe(ctri, "Midtones", [0.58, 0.28, 0.04, 1]);
            setPropSafe(ctri, "Shadows", [0.0, 0.0, 0.0, 1]);
        }
        var crfb = addEffectSafe(corona, "CC Radial Fast Blur", "CC Radial Fast Blur");
        if (crfb) {
            setPropSafe(crfb, "Center", [CX, CY]);
            setPropSafe(crfb, "Amount", 74);
            setExprSafe(crfb, "Amount", "62 + Math.sin(time * 2.0) * 16");
        }

        // =========================================================================
        // 3. FX_Solar_Eclipse_Ring (Blazing Gold Eclipse Horizon!)
        // =========================================================================
        var eclipse = comp.layers.addShape();
        eclipse.name = "FX_Solar_Eclipse_Ring";
        eclipse.blendingMode = BlendingMode.ADD;
        eclipse.property("Position").setValue([CX, CY]);
        var ecGrp = eclipse.property("Contents").addProperty("ADBE Vector Group");
        var ecC = ecGrp.property("Contents");
        var ecEll = ecC.addProperty("ADBE Vector Shape - Ellipse");
        ecEll.property("Size").setValue([380, 380]);
        var ecSt = ecC.addProperty("ADBE Vector Graphic - Stroke");
        ecSt.property("Color").setValue([1.0, 0.72, 0.22]);
        ecSt.property("Stroke Width").setValue(10);
        var ecTrim = ecC.addProperty("ADBE Vector Filter - Trim");
        ecTrim.property("Start").setValueAtTime(0.0, 50);
        ecTrim.property("Start").setValueAtTime(0.55, 0);
        ecTrim.property("End").setValueAtTime(0.0, 50);
        ecTrim.property("End").setValueAtTime(0.55, 100);
        easeProp(ecTrim.property("Start"), 25, 80);
        easeProp(ecTrim.property("End"), 25, 80);

        var ecSc = eclipse.property("Scale");
        ecSc.setValueAtTime(0.0, [55, 55]);
        ecSc.setValueAtTime(0.65, [108, 108]);
        ecSc.setValueAtTime(1.85, [185, 185]);
        easeProp(ecSc, 20, 80);

        var ecOp = eclipse.property("Opacity");
        ecOp.setValueAtTime(0.0, 0);
        ecOp.setValueAtTime(0.45, 95);
        ecOp.setValueAtTime(1.25, 42);
        ecOp.setValueAtTime(2.60, 0);

        var ecTd = addEffectSafe(eclipse, "ADBE Turbulent Displace", "Turbulent Displace");
        if (ecTd) {
            setPropSafe(ecTd, "Amount", 14);
            setPropSafe(ecTd, "Size", 42);
            setExprSafe(ecTd, "Evolution", "time * 160");
        }
        var ecGl = addEffectSafe(eclipse, "ADBE Glo2", "Glow");
        if (ecGl) {
            setPropSafe(ecGl, "Glow Threshold", 145);
            setPropSafe(ecGl, "Glow Radius", 34);
            setPropSafe(ecGl, "Glow Intensity", 1.15);
        }

        // =========================================================================
        // 4. FX_Gold_Astrolabe_Arcs (3 Concentric Brushed-Gold Precision Rings)
        // =========================================================================
        var astro = comp.layers.addShape();
        astro.name = "FX_Gold_Astrolabe_Arcs";
        astro.blendingMode = BlendingMode.ADD;
        astro.property("Position").setValue([CX, CY]);
        astro.property("Opacity").setValueAtTime(0.0, 0);
        astro.property("Opacity").setValueAtTime(0.60, 62);
        astro.property("Opacity").setValueAtTime(2.80, 26);
        var astroSpecs = [
            { size: 520, sw: 2.5, start: 10, end: 72, speed: 32, col: [1.0, 0.86, 0.48] },
            { size: 680, sw: 2.0, start: 0,  end: 42, speed: -24, col: [0.96, 0.68, 0.24] },
            { size: 840, sw: 1.5, start: 18, end: 64, speed: 16, col: [1.0, 0.92, 0.68] }
        ];
        var aRoot = astro.property("Contents");
        for (var ai = 0; ai < astroSpecs.length; ai++) {
            var sp = astroSpecs[ai];
            var ag = aRoot.addProperty("ADBE Vector Group");
            ag.name = "Arc_" + ai;
            var ac = ag.property("Contents");
            var aEll = ac.addProperty("ADBE Vector Shape - Ellipse");
            aEll.property("Size").setValue([sp.size, sp.size]);
            var aSt = ac.addProperty("ADBE Vector Graphic - Stroke");
            aSt.property("Color").setValue(sp.col);
            aSt.property("Stroke Width").setValue(sp.sw);
            var aTr = ac.addProperty("ADBE Vector Filter - Trim");
            aTr.property("Start").setValue(sp.start);
            aTr.property("End").setValue(sp.end);
            aTr.property("Offset").expression = "time * " + sp.speed;
        }
        var aGl = addEffectSafe(astro, "ADBE Glo2", "Glow");
        if (aGl) {
            setPropSafe(aGl, "Glow Threshold", 180);
            setPropSafe(aGl, "Glow Radius", 18);
            setPropSafe(aGl, "Glow Intensity", 0.70);
        }

        // =========================================================================
        // 5. FX_Anamorphic_Gold_Flare (Ultra-Sleek Cinema Horizontal Lens Streak)
        // =========================================================================
        var flare = comp.layers.addShape();
        flare.name = "FX_Anamorphic_Gold_Flare";
        flare.blendingMode = BlendingMode.ADD;
        flare.property("Position").setValue([CX, CY]);
        var flGrp = flare.property("Contents").addProperty("ADBE Vector Group");
        var flC = flGrp.property("Contents");
        var flRect = flC.addProperty("ADBE Vector Shape - Rect");
        flRect.property("Size").setValue([1720, 6]);
        flRect.property("Roundness").setValue(4);
        var flFill = flC.addProperty("ADBE Vector Graphic - Fill");
        flFill.property("Color").setValue([1.0, 0.90, 0.58]);
        var flSc = flare.property("Scale");
        flSc.setValueAtTime(0.0, [0, 100]);
        flSc.setValueAtTime(0.45, [115, 220]);
        flSc.setValueAtTime(0.95, [85, 65]);
        flSc.setValueAtTime(1.55, [0, 40]);
        easeProp(flSc, 20, 82);
        var flOp = flare.property("Opacity");
        flOp.setValueAtTime(0.0, 0);
        flOp.setValueAtTime(0.46, 92);
        flOp.setValueAtTime(0.85, 38);
        flOp.setValueAtTime(1.55, 0);
        var flGl = addEffectSafe(flare, "ADBE Glo2", "Glow");
        if (flGl) {
            setPropSafe(flGl, "Glow Threshold", 120);
            setPropSafe(flGl, "Glow Radius", 55);
            setPropSafe(flGl, "Glow Intensity", 1.35);
        }

        // =========================================================================
        // 6. FX_Gold_Embers (30 Twinkling Champagne-Gold Bokeh & Diamond Glints)
        // =========================================================================
        var embers = comp.layers.addShape();
        embers.name = "FX_Gold_Embers";
        embers.blendingMode = BlendingMode.ADD;
        var emRoot = embers.property("Contents");
        var emPalette = [
            [1.0, 0.94, 0.72],
            [1.0, 0.76, 0.28],
            [0.98, 0.56, 0.14],
            [1.0, 0.98, 0.90]
        ];
        var emCoords = [
            [240, 260, 18, 0.1], [410, 180, 12, 0.6], [620, 230, 22, 0.3],
            [860, 160, 14, 0.8], [1080, 210, 19, 0.4], [1340, 190, 13, 0.9],
            [1560, 250, 24, 0.2], [1710, 340, 14, 0.7], [310, 490, 16, 0.5],
            [1640, 560, 18, 1.0], [220, 740, 15, 0.35], [440, 820, 21, 0.75],
            [680, 870, 13, 0.25], [940, 890, 17, 0.65], [1180, 840, 22, 0.15],
            [1420, 810, 15, 0.55], [1660, 760, 20, 0.85], [530, 360, 25, 0.42],
            [740, 310, 14, 0.92], [1020, 330, 16, 0.52], [1260, 370, 23, 0.22],
            [1460, 420, 15, 0.78], [580, 690, 18, 0.48], [820, 740, 13, 0.88],
            [1090, 710, 19, 0.32], [1330, 680, 16, 0.68], [480, 600, 12, 0.18],
            [1500, 620, 14, 0.82], [900, 420, 11, 0.44], [1150, 510, 12, 0.96]
        ];
        for (var ei = 0; ei < emCoords.length; ei++) {
            var ec = emCoords[ei];
            var eg = emRoot.addProperty("ADBE Vector Group");
            eg.name = "Ember_" + ei;
            var egc = eg.property("Contents");
            var isStar = (ei % 2 === 0);
            var shp = egc.addProperty(isStar ? "ADBE Vector Shape - Star" : "ADBE Vector Shape - Ellipse");
            if (isStar) {
                shp.property("Type").setValue(1);
                shp.property("Points").setValue(4);
                shp.property("Outer Radius").setValue(ec[2]);
                shp.property("Inner Radius").setValue(ec[2] * 0.15);
            } else {
                shp.property("Size").setValue([ec[2] * 0.55, ec[2] * 0.55]);
            }
            var ef = egc.addProperty("ADBE Vector Graphic - Fill");
            ef.property("Color").setValue(emPalette[ei % emPalette.length]);
            var eTr = eg.property("Transform");
            eTr.property("Position").expression =
                "[" + (ec[0] - CX) + " + Math.sin(time * 0.7 + " + ec[3] + ") * 18, " +
                (ec[1] - CY) + " - time * " + (8 + (ei % 4) * 5) + "]";
            eTr.property("Scale").expression =
                "var s = Math.sin((time + " + ec[3] + ") * 3.1) * 0.5 + 0.5; var v = 20 + s * s * 105; [v, v];";
            if (isStar) {
                eTr.property("Rotation").expression = "time * " + (14 + (ei % 5) * 7);
            }
        }
        var emGl = addEffectSafe(embers, "ADBE Glo2", "Glow");
        if (emGl) {
            setPropSafe(emGl, "Glow Threshold", 155);
            setPropSafe(emGl, "Glow Radius", 22);
            setPropSafe(emGl, "Glow Intensity", 0.90);
        }

        // =========================================================================
        // 7. FX_Nuvio_Play_Gold (EXACT 5-Facet Nuvio Play Emblem in Liquid Gold!)
        // =========================================================================
        var play = comp.layers.addShape();
        play.name = "FX_Nuvio_Play_Gold";
        play.threeDLayer = true;
        play.motionBlur = true;
        var pRoot = play.property("Contents");

        // Stack TOP-TO-BOTTOM matching official Nuvio ribbon fold layering!
        var facetSpecs = [
            { name: "Play",       col: [1.0, 0.99, 0.94] },
            { name: "Upper fold", col: [1.0, 0.90, 0.52] },
            { name: "Lower fold", col: [0.80, 0.50, 0.10] },
            { name: "Aqua",       col: [1.0, 0.84, 0.36] },
            { name: "Iris",       col: [0.88, 0.58, 0.14] },
            { name: "Indigo",     col: [0.68, 0.40, 0.08] }
        ];
        for (var fi = 0; fi < facetSpecs.length; fi++) {
            var fs = facetSpecs[fi];
            var fg = pRoot.addProperty("ADBE Vector Group");
            fg.name = fs.name;
            var fc = fg.property("Contents");
            var pathProp = fc.addProperty("ADBE Vector Shape - Group");
            pathProp.property("Path").setValue(makeShapeFromData(DATA.symbol[fs.name], 0, 0));
            var ff = fc.addProperty("ADBE Vector Graphic - Fill");
            ff.property("Color").setValue(fs.col);
            if (fs.name !== "Play") {
                var fst = fc.addProperty("ADBE Vector Graphic - Stroke");
                fst.property("Color").setValue([1.0, 0.95, 0.72]);
                fst.property("Stroke Width").setValue(1.5);
                fst.property("Opacity").setValue(55);
            }
        }

        var finalSymX = CX + DATA.symbolOffsetX;
        var pPos = play.property("Position");
        pPos.setValueAtTime(0.0, [CX, CY, -620]);
        pPos.setValueAtTime(0.50, [CX, CY, 0]);
        pPos.setValueAtTime(0.92, [CX, CY, 0]);
        pPos.setValueAtTime(1.62, [finalSymX, CY, 0]);
        easeProp(pPos, 28, 84);

        var pSc = play.property("Scale");
        pSc.setValueAtTime(0.0, [24, 24, 24]);
        pSc.setValueAtTime(0.48, [120, 120, 120]);
        pSc.setValueAtTime(0.86, [106, 106, 106]);
        pSc.setValueAtTime(1.62, [102, 102, 102]);
        easeProp(pSc, 22, 80);

        var pRY = play.property("Y Rotation");
        pRY.setValueAtTime(0.0, -240);
        pRY.setValueAtTime(0.68, 18);
        pRY.setValueAtTime(1.08, -22);
        pRY.setValueAtTime(1.68, 0);
        easeProp(pRY, 25, 82);

        var pBev = addEffectSafe(play, "ADBE Bevel Alpha", "Bevel Alpha");
        if (pBev) {
            setPropSafe(pBev, "Edge Thickness", 4);
            setPropSafe(pBev, "Light Intensity", 1.0);
            setPropSafe(pBev, "Light Angle", -42);
        }
        var pSweep = addEffectSafe(play, "CC Light Sweep", "CC Light Sweep");
        if (pSweep) {
            setPropSafe(pSweep, "Direction", -32);
            setPropSafe(pSweep, "Width", 76);
            setPropSafe(pSweep, "Sweep Intensity", 92);
            setPropSafe(pSweep, "Edge Intensity", 58);
            setExprSafe(pSweep, "Center", "[linear(time % 2.4, 0.2, 1.8, 380, 1520), 540]");
        }
        var pGl = addEffectSafe(play, "ADBE Glo2", "Glow");
        if (pGl) {
            setPropSafe(pGl, "Glow Threshold", 195);
            setPropSafe(pGl, "Glow Radius", 26);
            setPropSafe(pGl, "Glow Intensity", 0.62);
        }

        // =========================================================================
        // 8. EXACT Vector "nuvio" Letters (N -> U -> V -> I -> O, dotless i!)
        //    Individual 3D Staggered Kinetic Reveal + Champagne-Gold Chrome Sweep!
        // =========================================================================
        var letterOrder = ["N", "U", "V", "I", "O"];
        var letterColors = {
            "N": [1.0, 0.94, 0.74],
            "U": [1.0, 0.88, 0.58],
            "V": [1.0, 0.82, 0.44],
            "I": [1.0, 0.86, 0.52],
            "O": [0.98, 0.78, 0.36]
        };
        for (var li = 0; li < letterOrder.length; li++) {
            var ch = letterOrder[li];
            var paths = DATA.letters[ch];
            var lyr = comp.layers.addShape();
            lyr.name = "FX_Letter_" + ch;
            lyr.threeDLayer = true;
            lyr.motionBlur = true;

            var lRoot = lyr.property("Contents");
            var lGrp = lRoot.addProperty("ADBE Vector Group");
            lGrp.name = "Glyph_" + ch;
            var lc = lGrp.property("Contents");

            for (var pi = 0; pi < paths.length; pi++) {
                var pItem = lc.addProperty("ADBE Vector Shape - Group");
                pItem.property("Path").setValue(makeShapeFromData(paths[pi], 0, 0));
            }
            if (ch === "O" && paths.length === 2) {
                var mp = lc.addProperty("ADBE Vector Filter - Merge");
                mp.property("Mode").setValue(5); // Exclude Intersections -> true transparent hole!
            }
            var lf = lc.addProperty("ADBE Vector Graphic - Fill");
            lf.property("Color").setValue(letterColors[ch]);
            var ls = lc.addProperty("ADBE Vector Graphic - Stroke");
            ls.property("Color").setValue([1.0, 0.82, 0.36]);
            ls.property("Stroke Width").setValue(2.0);

            var t0 = 0.92 + li * 0.09;
            var t1 = t0 + 0.52;
            var lPos = lyr.property("Position");
            lPos.setValueAtTime(t0, [CX + 140, CY, 220]);
            lPos.setValueAtTime(t1, [CX, CY, 0]);
            easeProp(lPos, 20, 86);

            var lOp = lyr.property("Opacity");
            lOp.setValueAtTime(t0, 0);
            lOp.setValueAtTime(t0 + 0.24, 100);

            var lRY = lyr.property("Y Rotation");
            lRY.setValueAtTime(t0, 34);
            lRY.setValueAtTime(t1, 0);
            easeProp(lRY, 20, 86);

            var lBev = addEffectSafe(lyr, "ADBE Bevel Alpha", "Bevel Alpha");
            if (lBev) {
                setPropSafe(lBev, "Edge Thickness", 3.5);
                setPropSafe(lBev, "Light Intensity", 0.9);
                setPropSafe(lBev, "Light Angle", -38);
            }
            var lSw = addEffectSafe(lyr, "CC Light Sweep", "CC Light Sweep");
            if (lSw) {
                setPropSafe(lSw, "Direction", -28);
                setPropSafe(lSw, "Width", 85);
                setPropSafe(lSw, "Sweep Intensity", 60);
                setPropSafe(lSw, "Edge Intensity", 38);
                setExprSafe(lSw, "Center", "[linear((time + 0.3) % 2.4, 1.0, 2.2, 680, 1680), 540]");
            }
            var lGl = addEffectSafe(lyr, "ADBE Glo2", "Glow");
            if (lGl) {
                setPropSafe(lGl, "Glow Threshold", 232);
                setPropSafe(lGl, "Glow Radius", 16);
                setPropSafe(lGl, "Glow Intensity", 0.22);
            }
        }

        // =========================================================================
        // 9. ADJ_Gold_Cinema_Grade (Warm Contrast Polish — ZERO blowout!)
        // =========================================================================
        var adj = comp.layers.addSolid([1, 1, 1], "ADJ_Gold_Cinema_Grade", W, H, 1.0, DUR);
        adj.adjustmentLayer = true;
        var aVib = addEffectSafe(adj, "ADBE Vibrance", "Vibrance");
        if (aVib) {
            setPropSafe(aVib, "Vibrance", 26);
            setPropSafe(aVib, "Saturation", 8);
        }
        var aGl = addEffectSafe(adj, "ADBE Glo2", "Glow");
        if (aGl) {
            setPropSafe(aGl, "Glow Threshold", 236);
            setPropSafe(aGl, "Glow Radius", 26);
            setPropSafe(aGl, "Glow Intensity", 0.16);
        }

        comp.time = 1.95;
        comp.openInViewer();

        var outDir = new Folder("F:/MyGithub/NuvioTV-Fast/design/after_effects");
        if (!outDir.exists) outDir.create();
        app.project.save(new File("F:/MyGithub/NuvioTV-Fast/design/after_effects/Nuvio_Gold_Eclipse_FX.aep"));

        return {
            status: "success",
            compName: comp.name,
            compId: comp.id,
            numLayers: comp.numLayers,
            duration: comp.duration,
            frameRate: comp.frameRate
        };
    } catch (err) {
        return {
            status: "error",
            message: err.toString(),
            line: err.line
        };
    } finally {
        app.endUndoGroup();
    }
})();

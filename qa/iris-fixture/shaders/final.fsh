#version 330 compatibility
// ChromaVisuals original QA-only mild warm tint. The source is Iris colortex0.
uniform sampler2D colortex0;
in vec2 cvQaUv;
out vec4 cvQaPixel;
// A tiny QA-only lower-left witness, outside the analysis crops. Two adjacent
// RGB stripes are not natural world geometry; they prove this final pass executed.
void main() {
    vec3 scene = texture(colortex0, cvQaUv).rgb;
    vec3 tint = vec3(1.00, 0.97, 0.93);
    cvQaPixel = vec4(clamp(scene * tint + vec3(0.008, 0.0, 0.004), 0.0, 1.0), 1.0);
    if (cvQaUv.y > 0.07 && cvQaUv.y < 0.10) {
        if (cvQaUv.x > 0.01 && cvQaUv.x < 0.04) cvQaPixel = vec4(0.8353,0.1961,0.7216,1.0);
        if (cvQaUv.x > 0.04 && cvQaUv.x < 0.07) cvQaPixel = vec4(0.1137,0.8078,0.3333,1.0);
    }
}

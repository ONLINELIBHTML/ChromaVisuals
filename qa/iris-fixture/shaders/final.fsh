#version 330 compatibility
// ChromaVisuals original QA-only mild warm tint. The source is Iris colortex0.
uniform sampler2D colortex0;
in vec2 cvQaUv;
out vec4 cvQaPixel;
void main() {
    vec3 scene = texture(colortex0, cvQaUv).rgb;
    vec3 tint = vec3(1.00, 0.97, 0.93);
    cvQaPixel = vec4(clamp(scene * tint + vec3(0.008, 0.0, 0.004), 0.0, 1.0), 1.0);
}

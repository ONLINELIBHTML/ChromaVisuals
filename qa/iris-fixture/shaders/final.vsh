#version 330 compatibility
// ChromaVisuals original QA-only full-screen pass; no external code or art.
out vec2 cvQaUv;
void main() {
    cvQaUv = gl_MultiTexCoord0.xy;
    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
}

// ARM ADDP takes adjacent pairs in a, followed by adjacent pairs in b.
typedef unsigned char bytes __attribute__((vector_size(16)));
bytes bench_pairwise(bytes a, bytes b) {
    return __builtin_shufflevector(a,b,0,2,4,6,8,10,12,14,16,18,20,22,24,26,28,30)
         + __builtin_shufflevector(a,b,1,3,5,7,9,11,13,15,17,19,21,23,25,27,29,31);
}
bytes bench_lookup(bytes table, bytes indices) {
    bytes result;
    for (int i=0; i<16; i++) result[i] = indices[i]<16 ? table[indices[i]] : 0;
    return result;
}

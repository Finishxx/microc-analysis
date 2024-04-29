f() {
  var p,q,x,y,z;
  p = alloc null;
  x = y;
  x = z;
  *p = z;
  p = q;
  q = &y;
  x = *p;
  p = &z;
  return 0;
}

f() {
  var a,b,c,d;
  b = &a;
  a = &c;
  d = a;
  *d = b;
  a = *d;
  return 0;
}

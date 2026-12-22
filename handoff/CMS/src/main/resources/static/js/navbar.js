function navLinkChoice() {
  const timeOut = setTimeout(navCloseClick, 500);
}
function navCloseClick() {
  let offCanvaNavbarButtonClose = document.getElementById("navbarOffcanvaCloseButton");
  offCanvaNavbarButtonClose.click();
}

document.addEventListener("DOMContentLoaded", function () {
  let navOffcanvas = document.getElementById("offcanvasExample");
  let bsNavOffcanvas = new bootstrap.Offcanvas(navOffcanvas);

  document
    .getElementById("openNavOffcanvas")
    .addEventListener("click", function (e) {
      e.preventDefault();
      e.stopPropagation();
      bsNavOffcanvas.toggle();
    });
});
// Płynne przewijanie dopiero po wczytaniu (_shared.scss).
window.addEventListener('load', () => setTimeout(() => document.documentElement.classList.add('ready')));
